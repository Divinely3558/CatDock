package com.catdock.app.data

import com.catdock.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * GitHub 发行版信息（只取更新检查需要的字段）。
 */
data class GithubRelease(
    val tagName: String,
    val htmlUrl: String,
    val body: String,
    val publishedAt: String,
)

/**
 * 更新检查结果。
 * · [UpdateResult.Latest] 已是最新
 * · [UpdateResult.Available] 有新版本
 * · [UpdateResult.NoRelease] 仓库还没有正式 Release（404）
 * · [UpdateResult.Failed] 网络 / 限流 / 解析失败，message 可直接展示
 */
sealed class UpdateResult {
    data class Latest(val version: String) : UpdateResult()
    data class Available(val release: GithubRelease) : UpdateResult()
    data class NoRelease(val repoUrl: String) : UpdateResult()
    data class Failed(val message: String) : UpdateResult()
}

/**
 * 通过 GitHub 公开 Release API 检查更新，无需令牌（未认证限流 60 次/小时/IP）。
 *
 * 只做版本发现与跳转，不做应用内 APK 下载安装：安装包通过 GitHub Releases 页面分发，
 * 浏览器打开后由用户确认下载，避免申请「安装未知应用」权限与维护 APK 安装链路。
 */
class UpdateChecker {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun check(): UpdateResult = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url(RELEASE_API)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "CatDock-Android")
                .build()
            client.newCall(request).execute().use { resp ->
                when (resp.code) {
                    404 -> return@use UpdateResult.NoRelease(REPO_URL)
                    403 -> return@use UpdateResult.Failed("GitHub 访问受限（可能触发匿名限流），请稍后再试")
                    !in 200..299 -> return@use UpdateResult.Failed("GitHub 返回 ${resp.code}")
                }
                val raw = resp.body?.string().orEmpty()
                val dto = json.decodeFromString(GithubReleaseDto.serializer(), raw)
                val release = GithubRelease(
                    tagName = dto.tagName,
                    htmlUrl = dto.htmlUrl.ifBlank { RELEASES_URL },
                    body = dto.body.trim(),
                    publishedAt = dto.publishedAt,
                )
                if (isNewer(release.tagName, BuildConfig.VERSION_NAME)) {
                    UpdateResult.Available(release)
                } else {
                    UpdateResult.Latest(normalize(release.tagName))
                }
            }
        }.getOrElse { e ->
            UpdateResult.Failed("网络异常：${e.message ?: "无法连接 GitHub"}")
        }
    }

    @Serializable
    private data class GithubReleaseDto(
        @SerialName("tag_name") val tagName: String = "",
        @SerialName("html_url") val htmlUrl: String = "",
        val body: String = "",
        @SerialName("published_at") val publishedAt: String = "",
    )

    companion object {
        const val REPO_URL = "https://github.com/Divinely3558/CatDock"
        const val RELEASES_URL = "$REPO_URL/releases"
        private const val RELEASE_API =
            "https://api.github.com/repos/Divinely3558/CatDock/releases/latest"

        /** 去掉 v 前缀，取 X.Y.Z 主体；预发布标记（a/b/rc）单独比较 */
        private fun normalize(tag: String): String =
            tag.trim().removePrefix("v").removePrefix("V").substringBefore('-').substringBefore('+')

        /**
         * 版本比较：当前 App 版本是否低于 Release tag。
         * 支持 X.Y.Z 与常见预发布后缀（-a/-b/-rc 视为低于正式版）。
         */
        fun isNewer(tag: String, current: String): Boolean {
            val latest = parse(tag)
            val cur = parse(current)
            val cmp = compareCore(latest.core, cur.core)
            if (cmp != 0) return cmp > 0
            // 核心版本相同：预发布 < 正式 < post
            return when {
                latest.pre != null && cur.pre == null -> false
                latest.pre == null && cur.pre != null -> true
                latest.pre != null && cur.pre != null -> latest.preNum > cur.preNum
                latest.post != null && cur.post == null -> true
                else -> false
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
