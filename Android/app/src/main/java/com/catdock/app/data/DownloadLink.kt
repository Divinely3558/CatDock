package com.catdock.app.data

import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow

/** 外部投递（影迷 → 1DM 桥 → catdock://）待处理的下载请求 */
object PendingDownload {
    val req = MutableStateFlow<DownloadReq?>(null)
}

private val DOWNLOAD_URL_RE = Regex("""https?://\S+""")

/** 解析 catdock://download?url=...&name=...；非法链接返回 null */
fun parseDownloadUri(uri: Uri?): DownloadReq? {
    if (uri == null || uri.scheme != "catdock") return null
    val url = uri.getQueryParameter("url")?.trim().orEmpty()
    if (!DOWNLOAD_URL_RE.matches(url)) return null
    val name = uri.getQueryParameter("name")?.trim()?.take(120)?.ifBlank { null }
    return DownloadReq(url = url, saveName = name)
}
