package idm.internet.download.manager

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/**
 * 1DM+ 兼容桥：
 * 影迷等应用把下载 intent 写死给 1DM 包名，这里接住后弹一个极简确认框（链接 + 文件名），
 * 用户确认后转发 catdock://download 给 CatDock，由服务器下载。
 */
class Downloader : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val link = parseLink(intent)
        if (link == null) {
            Toast.makeText(this, "未识别到下载链接", Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        showConfirmDialog(link)
    }

    private fun showConfirmDialog(link: Link) {
        val pad = (16 * resources.displayMetrics.density).toInt()
        val density = resources.displayMetrics.density

        val linkView = TextView(this).apply {
            text = link.url
            textSize = 12f
            setTextIsSelectable(true)
            maxLines = 4
        }
        val nameInput = EditText(this).apply {
            setText(link.name.orEmpty())
            hint = "文件名"
            inputType = InputType.TYPE_CLASS_TEXT
            isSingleLine = true
        }

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, (pad * 0.5f).toInt(), pad, 0)
            addView(
                linkView,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ),
            )
            addView(
                nameInput,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { topMargin = (12 * density).toInt() },
            )
        }

        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("下载")
            .setView(box)
            .setNegativeButton("取消") { _, _ -> finish() }
            .setPositiveButton("开始下载") { _, _ ->
                val name = nameInput.text.toString().trim().ifEmpty { null }
                forward(link.url, name)
                finish()
            }
            .setOnCancelListener { finish() }
            .show()
    }

    /** 转发给 CatDock 主包 */
    private fun forward(url: String, name: String?) {
        val target = Uri.Builder()
            .scheme("catdock")
            .authority("download")
            .appendQueryParameter("url", url)
            .apply { if (name != null) appendQueryParameter("name", name) }
            .build()
        try {
            startActivity(
                Intent(Intent.ACTION_VIEW, target).apply {
                    setPackage(CATDOCK_PACKAGE)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                },
            )
        } catch (_: Exception) {
            Toast.makeText(this, "未安装 CatDock，无法下载", Toast.LENGTH_LONG).show()
        }
    }

    private data class Link(val url: String, val name: String?)

    private fun parseLink(intent: Intent?): Link? {
        if (intent == null) return null

        // 1) intent.data：可能是 http(s)，也可能是 idmdownload://<url>
        val fromData = extractUrl(intent.dataString)

        // 2) 分享文本 / 其它字符串 extra
        val extras = intent.extras
        val textCandidates = buildList {
            intent.getStringExtra(Intent.EXTRA_TEXT)?.let(::add)
            intent.getStringExtra(Intent.EXTRA_SUBJECT)?.let(::add)
            extras?.keySet()?.forEach { key ->
                (extras.get(key) as? String)?.let(::add)
            }
        }
        val url = fromData ?: textCandidates.firstNotNullOfOrNull(::extractUrl) ?: return null

        // 3) 文件名：优先 title，其次 name/filename，最后取第一个非链接文本
        val nameKeys = listOf("title", "name", "filename", "file_name")
        val name = nameKeys.firstNotNullOfOrNull { key ->
            extras?.getString(key)?.trim()?.takeIf { it.isNotEmpty() && extractUrl(it) == null }
        } ?: textCandidates.firstOrNull { it.isNotBlank() && extractUrl(it) == null && it.length <= 120 }
            ?.trim()

        return Link(url, name)
    }

    /** 从任意字符串里提取第一个 http(s) 链接，兼容 percent 编码 */
    private fun extractUrl(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        URL_RE.find(raw)?.value?.let { return it }
        val decoded = runCatching { Uri.decode(raw) }.getOrNull()
        return decoded?.let { URL_RE.find(it)?.value }
    }

    private companion object {
        const val CATDOCK_PACKAGE = "com.catdock.app"
        val URL_RE = Regex("""https?://[^\s"'<>]+""")
    }
}
