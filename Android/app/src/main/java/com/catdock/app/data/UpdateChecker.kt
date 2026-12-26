package com.catdock.app.data

import com.catdock.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * 单个发行平台的最新版本信息（Gitee / GitHub 共用结构）。
 *
 * @param apkUrl 主安装包（catdock-vX.Y.Z-release.apk）直链；
 *   平台未提供资产时为 null，UI 回退打开发行页。
 * @param checksumUrl 同版本 SHA256SUMS 校验文件直链；平台未提供时为 null，
 *   下载器回退按 APK 链接同目录推导。
 */
data class ReleaseSource(
    val platform: String,
    val tagName: String,
    val pageUrl: String,
    val apkUrl: String?,
    val checksumUrl: String?,
    val body: String,
)

/**
 * 更新检查结果。
 * · [UpdateResult.Latest] 双平台均无新版本
 * · [UpdateResult.Available] 至少一个平台有新版本，[sources] 按版本从新到旧排列，
 *   同版本时 Gitee 在前（国内下载更快）
 * · [UpdateResult.NoRelease] 两个平台都还没有正式 Release
 * · [UpdateResult.Failed] 双平台均网络/解析失败，message 可直接展示
 */
sealed class UpdateResult {
    data class Latest(val version: String) : UpdateResult()
    data class Available(val sources: List<ReleaseSource>) : UpdateResult()
    data class NoRelease(val urls: List<String>) : UpdateResult()
    data class Failed(val message: String) : UpdateResult()
}

/**
 * 双平台更新检查：Gitee（国内优先）与 GitHub 公开 Release API 并行查询，
 * 均无需令牌。任一源可用即给出结果；版本比较复用 [isNewer]。
 *
 * 下载采用浏览器/系统下载器打开 APK 直链（ACTION_VIEW），不在应用内安装，
 * 因此无需「安装未知应用」权限与 FileProvider 安装链路。
 */
class UpdateChecker {

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun check(): UpdateResult = withContext(Dispatchers.IO) {
        val gitee = async { fetch(SourceSpec.GITEE) }
        val github = async { fetch(SourceSpec.GITHUB) }
        val outcomes = listOf(gitee.await(), github.await())

        val ready = outcomes.mapNotNull { it.release }
        if (ready.isEmpty()) {
            return@withContext if (outcomes.all { it.notFound }) {
                UpdateResult.NoRelease(listOf(GITEE_URL, GITHUB_URL))
            } else {
                val reasons = outcomes.mapNotNull { it.error }.distinct()
                UpdateResult.Failed(
                    "暂时无法连接更新服务器（${reasons.joinToString("；").ifBlank { "未知错误" }}），请稍后重试",
                )
            }
        }

        val newestTag = ready.maxByOrNull { compareVersions(it.tagName, BuildConfig.VERSION_NAME) }!!.tagName
        val hasUpdate = ready.any { isNewer(it.tagName, BuildConfig.VERSION_NAME) }
        if (!hasUpdate) {
            UpdateResult.Latest(normalize(newestTag))
        } else {
            // 版本新的在前；同版本时把本地区首选源（大陆 Gitee / 其他 GitHub）排在前面
            val preferred = preferredPlatform()
            val sorted = ready.sortedWith { a, b ->
                val byVersion = compareVersions(b.tagName, a.tagName)
                if (byVersion != 0) {
                    byVersion
                } else {
                    when {
                        a.platform == preferred && b.platform != preferred -> -1
                        b.platform == preferred && a.platform != preferred -> 1
                        else -> 0
                    }
                }
            }
            UpdateResult.Available(sorted)
        }
    }

    /** 拉取单个平台的 latest release；404 视为「暂无发行版」，其余失败记录原因。 */
    private fun fetch(spec: SourceSpec): FetchOutcome {
        return runCatching {
            val request = Request.Builder()
                .url(spec.apiUrl)
                .header("Accept", "application/json")
                .header("User-Agent", "CatDock-Android")
                .build()
            client.newCall(request).execute().use { resp ->
                when (resp.code) {
                    404 -> return@use FetchOutcome.notFound()
                    403 -> return@use FetchOutcome.error("${spec.platform} 访问受限（可能触发限流）")
                    !in 200..299 -> return@use FetchOutcome.error("${spec.platform} 返回 ${resp.code}")
                }
                val raw = resp.body?.string().orEmpty()
                val dto = json.decodeFromString(ReleaseDto.serializer(), raw)
                if (dto.tagName.isBlank()) return@use FetchOutcome.notFound()
                FetchOutcome.ok(
                    ReleaseSource(
                        platform = spec.platform,
                        tagName = dto.tagName,
                        pageUrl = spec.pageUrl(dto.tagName),
                        apkUrl = pickMainApk(dto.assets),
                        checksumUrl = pickChecksum(dto.assets, dto.tagName),
                        body = dto.body.trim(),
                    ),
                )
            }
        }.getOrElse { e ->
            FetchOutcome.error("${spec.platform} 网络异常：${e.message ?: "无法连接"}")
        }
    }

    /**
     * 只选主安装包 catdock-vX.Y.Z-release.apk（平台偶尔会改名成 .apk.zip，一并接受），
     * 排除桥接包、源码 zip/tar.gz 与校验文件。
     */
    private fun pickMainApk(assets: List<AssetDto>): String? {
        val mainApk = Regex("""catdock-v\d+\.\d+\.\d+[-\w.]*-release\.apk(\.zip)?$""", RegexOption.IGNORE_CASE)
        return assets.firstOrNull { asset ->
            val name = asset.name.ifBlank { asset.url.substringAfterLast('/') }
            // 源码包是仓库 tag 的 zip/tar.gz，名字里没有 -release.apk
            mainApk.matches(name) && !name.contains("bridge", ignoreCase = true)
        }?.url?.takeIf { it.isNotBlank() }
    }

    /**
     * 取 SHA256SUMS 校验文件直链：优先 `SHA256SUMS-<版本>.txt`，否则任意 SHA256SUMS 开头文件。
     * 两平台的下载链接结构不同（Gitee 附件并非 releases/download 目录），必须从 assets 里取。
     */
    private fun pickChecksum(assets: List<AssetDto>, tagName: String): String? {
        val version = normalize(tagName)
        val exact = assets.firstOrNull { asset ->
            val name = asset.name.ifBlank { asset.url.substringAfterLast('/') }
            name.equals("SHA256SUMS-$version.txt", ignoreCase = true)
        }
        val matched = exact ?: assets.firstOrNull { asset ->
            val name = asset.name.ifBlank { asset.url.substringAfterLast('/') }
            name.startsWith("SHA256SUMS", ignoreCase = true) && name.endsWith(".txt", ignoreCase = true)
        }
        return matched?.url?.takeIf { it.isNotBlank() }
    }

    @Serializable
    private data class ReleaseDto(
        @SerialName("tag_name") val tagName: String = "",
        @SerialName("html_url") val htmlUrl: String = "",
        val body: String = "",
        val assets: List<AssetDto> = emptyList(),
    )

    @Serializable
    private data class AssetDto(
        val name: String = "",
        @SerialName("browser_download_url") val url: String = "",
    )

    private data class FetchOutcome(
        val release: ReleaseSource?,
        val notFound: Boolean,
        val error: String?,
    ) {
        companion object {
            fun ok(release: ReleaseSource) = FetchOutcome(release, false, null)
            fun notFound() = FetchOutcome(null, true, null)
            fun error(message: String) = FetchOutcome(null, false, message)
        }
    }

    private data class SourceSpec(
        val platform: String,
        val apiUrl: String,
        val pageUrl: (String) -> String,
    ) {
        companion object {
            val GITEE = SourceSpec(
                PLATFORM_GITEE,
                "https://gitee.com/api/v5/repos/Portly6152/catdock/releases/latest",
                { tag -> "$GITEE_URL/releases/tag/$tag" },
            )
            val GITHUB = SourceSpec(
                PLATFORM_GITHUB,
                "https://api.github.com/repos/Divinely3558/CatDock/releases/latest",
                { tag -> "$GITHUB_URL/releases/tag/$tag" },
            )
        }
    }

    companion object {
        const val PLATFORM_GITEE = "Gitee"
        const val PLATFORM_GITHUB = "GitHub"

        /**
         * 默认下载源：大陆地区（Locale 国家码 CN）走 Gitee，港澳台与国外走 GitHub。
         * 仅作为首选，下载失败时 UI 会自动切到另一个源重试。
         */
        fun preferredPlatform(): String =
            if (java.util.Locale.getDefault().country.equals("CN", ignoreCase = true)) {
                PLATFORM_GITEE
            } else {
                PLATFORM_GITHUB
            }

        const val GITEE_URL = "https://gitee.com/Portly6152/catdock"
        const val GITHUB_URL = "https://github.com/Divinely3558/CatDock"

        /** 供外部持久化/比对忽略版本时使用：去掉 v 前缀与预发布后缀。 */
        fun normalizeTag(tag: String): String = normalize(tag)

        /** 去掉 v 前缀，取 X.Y.Z 主体；预发布标记（a/b/rc）单独比较 */
        private fun normalize(tag: String): String =
            tag.trim().removePrefix("v").removePrefix("V").substringBefore('-').substringBefore('+')

        /**
         * 版本比较：当前 App 版本是否低于 Release tag。
         * 支持 X.Y.Z 与常见预发布后缀（-a/-b/-rc 视为低于正式版）。
         */
        fun isNewer(tag: String, current: String): Boolean = compareVersions(tag, current) > 0

        /** 比较两个版本号，返回 -1/0/1；[tag] 与 [current] 都可带 v 前缀。 */
        fun compareVersions(tag: String, current: String): Int {
            val latest = parse(tag)
            val cur = parse(current)
            val cmp = compareCore(latest.core, cur.core)
            if (cmp != 0) return cmp
            // 核心版本相同：预发布 < 正式 < post
            return when {
                latest.pre != null && cur.pre == null -> -1
                latest.pre == null && cur.pre != null -> 1
                latest.pre != null && cur.pre != null -> latest.preNum.compareTo(cur.preNum)
                latest.post != null && cur.post == null -> 1
                else -> 0
            }
        }

        private data class Parsed(
            val core: List<Int>,
            val pre: String?,
            val preNum: Int,
            val post: Int?,
        )

        private fun parse(version: String): Parsed {
            val v = version.trim().removePrefix("v").removePrefix("V")
            val corePart = v.substringBefore('-').substringBefore('+')
            val core = corePart.split('.').map { it.toIntOrNull() ?: 0 }
            val preMatch = Regex("""[.-](?:a|alpha|b|beta|rc|pre)(\d*)""", RegexOption.IGNORE_CASE).find(v)
            val pre = preMatch?.value
            val preNum = preMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
            val post = Regex("""\.post(\d+)""", RegexOption.IGNORE_CASE).find(v)
                ?.groupValues?.getOrNull(1)?.toIntOrNull()
            return Parsed(core, pre, preNum, post)
        }

        private fun compareCore(a: List<Int>, b: List<Int>): Int {
            for (i in 0 until maxOf(a.size, b.size)) {
                val av = a.getOrElse(i) { 0 }
                val bv = b.getOrElse(i) { 0 }
                if (av != bv) return if (av > bv) 1 else -1
            }
            return 0
        }
    }
}
