package com.catdock.app.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

/**
 * 应用内更新包下载与安装：
 * 1. 流式下载主 APK 到应用外部文件目录 update/（边写边算 SHA-256）；
 * 2. 拉取同版本 SHA256SUMS 校验完整性，失败即删除安装包；
 * 3. 通过 FileProvider 唤起系统包安装器；未授予「未知应用安装」时跳转系统设置。
 *
 * 非 root 设备无法跳过系统安装确认弹窗，这是 Android 的安全限制。
 */
class ApkInstaller(private val context: Context) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    /** @param downloaded 已下载字节；@param total 总字节，-1 表示服务器未返回长度 */
    data class Progress(val downloaded: Long, val total: Long)

    sealed class Outcome {
        /** 已唤起系统安装器 */
        data class InstallerOpened(val file: File) : Outcome()
        /** 需要先去系统设置允许本应用安装未知应用 */
        data class NeedPermission(val file: File, val settingsIntent: Intent) : Outcome()
        data class Failed(val message: String) : Outcome()
    }

    /**
     * 下载、校验并尝试安装。[onProgress] 在 IO 线程回调，UI 层自行切线程渲染。
     */
    suspend fun downloadAndInstall(
        source: ReleaseSource,
        onProgress: (Progress) -> Unit,
    ): Outcome = withContext(Dispatchers.IO) {
        val apkUrl = source.apkUrl
            ?: return@withContext Outcome.Failed("该平台未提供 APK 直链，请打开发行页下载")

        val version = source.tagName.removePrefix("v")
        // 优先用发行版资产里的真实校验文件地址（Gitee 附件不在 releases/download 目录下）
        val sumsUrl = source.checksumUrl?.takeIf { it.isNotBlank() }
            ?: (apkUrl.substringBeforeLast('/') + "/SHA256SUMS-$version.txt")
        val updateDir = File(context.getExternalFilesDir(null) ?: context.filesDir, UPDATE_DIR)
        updateDir.mkdirs()
        // 平台可能把安装包改名为 xxx.apk.zip，落盘时去掉多余的 .zip，保证安装器按 APK 处理
        val rawName = apkUrl.substringAfterLast('/').substringBefore('?')
        val fileName = rawName
            .takeIf { it.endsWith(".apk", true) || it.endsWith(".apk.zip", true) }
            ?.let { if (it.endsWith(".zip", true)) it.dropLast(4) else it }
            ?: "catdock-v$version-release.apk"
        val apk = File(updateDir, fileName)
        runCatching { if (apk.exists()) apk.delete() }

        // 1) 下载并同步计算摘要
        val digest = MessageDigest.getInstance("SHA-256")
        var httpError: String? = null
        var lastEmitMs = 0L
        val downloadOk = runCatching {
            client.newCall(Request.Builder().url(apkUrl).build()).execute().use { resp ->
                if (!resp.isSuccessful) {
                    httpError = "HTTP ${resp.code}"
                    return@use
                }
                val body = resp.body ?: return@use
                val total = body.contentLength()
                FileOutputStream(apk).use { out ->
                    body.byteStream().use { input ->
                        val buffer = ByteArray(64 * 1024)
                        var downloaded = 0L
                        while (true) {
                            coroutineContext.ensureActive()
                            val read = input.read(buffer)
                            if (read == -1) break
                            out.write(buffer, 0, read)
                            digest.update(buffer, 0, read)
                            downloaded += read
                            val now = System.currentTimeMillis()
                            if (now - lastEmitMs >= 120 || (total > 0 && downloaded >= total)) {
                                onProgress(Progress(downloaded, total))
                                lastEmitMs = now
                            }
                        }
                        out.flush()
                    }
                }
            }
        }.isSuccess

        if (!downloadOk) {
            runCatching { apk.delete() }
            return@withContext Outcome.Failed(
                "下载中断：${httpError ?: "网络异常，请重试"}",
            )
        }

        // 2) 拉取校验文件并比对（SHA256SUMS 形如：<hash>  <filename>）
        when (val checksum = fetchExpectedHash(sumsUrl, apk.name)) {
            is Checksum.Failed -> {
                runCatching { apk.delete() }
                return@withContext Outcome.Failed(
                    "无法获取 SHA256 校验文件（${checksum.reason}），请稍后重试或切换下载源",
                )
            }

            is Checksum.Ok -> {
                val actualHash = digest.digest().joinToString("") { "%02x".format(it) }
                if (!actualHash.equals(checksum.hash, ignoreCase = true)) {
                    runCatching { apk.delete() }
                    return@withContext Outcome.Failed("SHA256 校验失败，安装包可能损坏或被篡改，已取消安装")
                }
            }
        }

        // 3) 确认落盘文件确实是可安装的 APK（防止平台改名为 .zip 或分发包装 zip）
        val archive = runCatching {
            context.packageManager.getPackageArchiveInfo(apk.absolutePath, 0)
        }.getOrNull()
        if (archive == null) {
            runCatching { apk.delete() }
            return@withContext Outcome.Failed(
                "下载的文件不是有效的安装包（可能被下载源改名或包装），请切换下载源重试",
            )
        }

        // 4) 唤起安装器（可能需要未知来源授权）
        install(apk)
    }

    /** 已下载完成后，用户从系统设置授权回来，调用本方法继续安装。 */
    fun continueInstall(file: File): Outcome = install(file)

    private fun install(apk: File): Outcome {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return Outcome.NeedPermission(apk, intent)
        }
        return runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apk,
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            Outcome.InstallerOpened(apk)
        }.getOrElse { e ->
            Outcome.Failed("无法唤起安装器：${e.message ?: "未知错误"}")
        }
    }

    /** 校验文件获取结果：成功给出摘要，失败给出可展示的原因（如 Gitee 限流 429）。 */
    private sealed interface Checksum {
        data class Ok(val hash: String) : Checksum
        data class Failed(val reason: String) : Checksum
    }

    /**
     * 拉取 SHA256SUMS 并取出对应安装包的摘要。
     * Gitee 对 releases 下载偶尔返回 429 限流，这里退避重试 3 次；
     * 仍失败时把原因带回 UI，提示用户切换源或稍后重试。
     */
    private fun fetchExpectedHash(sumsUrl: String, apkName: String): Checksum {
        var lastReason = "网络异常"
        repeat(MAX_CHECKSUM_ATTEMPTS) { attempt ->
            val outcome = runCatching {
                client.newCall(Request.Builder().url(sumsUrl).build()).execute().use { resp ->
                    if (resp.code == 429) {
                        return@use Checksum.Failed("下载源限流 429")
                    }
                    if (!resp.isSuccessful) {
                        return@use Checksum.Failed("HTTP ${resp.code}")
                    }
                    val text = resp.body?.string().orEmpty()
                    val hash = text.lineSequence()
                        .map { it.trim() }
                        .filter { it.isNotBlank() }
                        .map { line ->
                            val parts = line.split(Regex("\\s+"), limit = 2)
                            val name = parts.getOrNull(1)?.trim()?.trim('*')
                            if (name == apkName) parts[0].lowercase() else null
                        }
                        .filterNotNull()
                        .firstOrNull()
                    if (hash == null) {
                        Log.w(TAG, "SHA256SUMS 未匹配 $apkName，内容=${text.take(200)}")
                        Checksum.Failed("校验文件缺少该安装包的摘要")
                    } else {
                        Checksum.Ok(hash)
                    }
                }
            }.getOrElse { e ->
                Log.w(TAG, "SHA256SUMS 请求异常：$sumsUrl", e)
                Checksum.Failed("网络异常：${e.message ?: "无法连接"}")
            }
            if (outcome is Checksum.Ok) return outcome
            lastReason = (outcome as Checksum.Failed).reason
            Log.w(TAG, "SHA256SUMS 第 ${attempt + 1} 次获取失败：$lastReason")
            if (attempt < MAX_CHECKSUM_ATTEMPTS - 1) {
                // 退避等待，避开限流窗口
                Thread.sleep(800L * (attempt + 1))
            }
        }
        return Checksum.Failed(lastReason)
    }

    companion object {
        private const val UPDATE_DIR = "update"
        private const val TAG = "CatDockApkInstaller"
        private const val MAX_CHECKSUM_ATTEMPTS = 3
    }
}
