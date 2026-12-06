package idm.internet.download.manager

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.catdock.idmbridge.ApiException
import com.catdock.idmbridge.AuthException
import com.catdock.idmbridge.BridgeApi
import com.catdock.idmbridge.BridgeConfig
import kotlin.concurrent.thread

/**
 * 1DM+ 兼容桥：
 * 影迷等应用把下载 intent 写死给 1DM 包名，这里接住后弹确认框，
 * 首次填写一次服务器与登录信息，之后直接调用 CatDock 服务端 /download，
 * 不再跳转 CatDock 主界面。
 */
class Downloader : Activity() {

    private lateinit var cfg: BridgeConfig

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        cfg = BridgeConfig(this)
        val link = parseLink(intent)
        if (link == null) {
            toast("未识别到下载链接")
            finish()
            return
        }
        showDialog(link, notice = null, expandSettings = !cfg.hasCredentials())
    }

    private fun showDialog(link: Link, notice: String?, expandSettings: Boolean) {
        val density = resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), 0)
        }

        val linkView = TextView(this).apply {
            text = link.url
            textSize = 12f
            setTextIsSelectable(true)
            maxLines = 4
        }
        root.addView(linkView)

        val nameInput = EditText(this).apply {
            setText(link.name.orEmpty())
            hint = "文件名"
            inputType = InputType.TYPE_CLASS_TEXT
            isSingleLine = true
        }
        root.addView(nameInput, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })

        // 可折叠的服务器设置
        val settingsTitle = TextView(this).apply {
            text = if (expandSettings) "服务器设置 ▴" else "服务器设置 ▾"
            textSize = 13f
            setPadding(0, dp(10), 0, dp(4))
        }
        root.addView(settingsTitle)

        val settings = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = if (expandSettings) View.VISIBLE else View.GONE
        }
        fun field(value: String, hint: String, password: Boolean = false): EditText =
            EditText(this).apply {
                setText(value)
                this.hint = hint
                inputType = if (password) {
                    InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                } else {
                    InputType.TYPE_CLASS_TEXT
                }
                isSingleLine = true
            }

        val baseUrlInput = field(cfg.baseUrl, "服务器地址，如 http://192.168.1.2:5010/前缀")
        val authKeyInput = field(cfg.authKey, "访问密钥（AUTH_KEY）")
        val userInput = field(cfg.user, "用户名")
        val passwordInput = field(cfg.password, "密码", password = true)
        val trustAllBox = CheckBox(this).apply {
            text = "信任自签名证书"
            textSize = 12f
            isChecked = cfg.trustAllCerts
        }
        listOf(baseUrlInput, authKeyInput, userInput, passwordInput).forEach {
            settings.addView(it, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })
        }
        settings.addView(trustAllBox)
        root.addView(settings)

        settingsTitle.setOnClickListener {
            val show = settings.visibility != View.VISIBLE
            settings.visibility = if (show) View.VISIBLE else View.GONE
            settingsTitle.text = if (show) "服务器设置 ▴" else "服务器设置 ▾"
        }

        if (!notice.isNullOrBlank()) {
            root.addView(
                TextView(this).apply {
                    text = notice
                    textSize = 12f
                    setTextColor(Color.parseColor("#D93025"))
                    setPadding(0, dp(8), 0, 0)
                },
            )
        }

        val scroll = ScrollView(this).apply { addView(root) }

        val dialog = AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("下载")
            .setView(scroll)
            .setNegativeButton("取消") { _, _ -> finish() }
            .setPositiveButton("开始下载", null)
            .setOnCancelListener { finish() }
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val url = link.url
                val name = nameInput.text.toString().trim().ifEmpty { null }
                val baseUrl = baseUrlInput.text.toString().trim()
                val authKey = authKeyInput.text.toString().trim()
                val user = userInput.text.toString().trim()
                val password = passwordInput.text.toString()

                val missing = when {
                    baseUrl.isBlank() -> "请填写服务器地址"
                    authKey.isBlank() -> "请填写访问密钥"
                    user.isBlank() -> "请填写用户名"
                    password.isBlank() -> "请填写密码"
                    else -> null
                }
                if (missing != null) {
                    settings.visibility = View.VISIBLE
                    settingsTitle.text = "服务器设置 ▴"
                    toast(missing)
                    return@setOnClickListener
                }

                // 保存后静默使用，后续不再弹设置
                val credentialChanged =
                    baseUrl != cfg.baseUrl || user != cfg.user || password != cfg.password
                cfg.baseUrl = baseUrl
                cfg.authKey = authKey
                cfg.user = user
                cfg.password = password
                cfg.trustAllCerts = trustAllBox.isChecked
                if (credentialChanged) cfg.clearToken()

                dialog.dismiss()
                submit(url, name)
            }
        }
        dialog.show()
    }

    private fun submit(url: String, name: String?) {
        thread {
            val result = try {
                Result.success(BridgeApi.submit(cfg, url, name))
            } catch (e: AuthException) {
                Result.failure(e)
            } catch (e: Exception) {
                Result.failure(e)
            }
            runOnUiThread {
                val error = result.exceptionOrNull()
                when {
                    error is AuthException -> {
                        cfg.clearToken()
                        showDialog(
                            Link(url, name),
                            notice = "登录失败：${error.message}，请检查并重新保存登录信息",
                            expandSettings = true,
                        )
                    }
                    error is ApiException -> {
                        toast("投递失败：${error.message}")
                        finish()
                    }
                    error != null -> {
                        toast("投递失败：${error.message ?: "网络异常"}")
                        finish()
                    }
                    else -> {
                        toast(result.getOrNull() ?: "已加入下载队列")
                        finish()
                    }
                }
            }
        }
    }

    private fun toast(text: String) {
        Toast.makeText(this, text, Toast.LENGTH_LONG).show()
    }

    private data class Link(val url: String, val name: String?)

    private fun parseLink(intent: Intent?): Link? {
        if (intent == null) return null

        val fromData = extractUrl(intent.dataString)
        val extras = intent.extras
        val textCandidates = buildList {
            intent.getStringExtra(Intent.EXTRA_TEXT)?.let(::add)
            intent.getStringExtra(Intent.EXTRA_SUBJECT)?.let(::add)
            extras?.keySet()?.forEach { key ->
                (extras.get(key) as? String)?.let(::add)
            }
        }
        val url = fromData ?: textCandidates.firstNotNullOfOrNull(::extractUrl) ?: return null

        val nameKeys = listOf("title", "name", "filename", "file_name")
        val name = nameKeys.firstNotNullOfOrNull { key ->
            extras?.getString(key)?.trim()?.takeIf { it.isNotEmpty() && extractUrl(it) == null }
        } ?: textCandidates.firstOrNull { it.isNotBlank() && extractUrl(it) == null && it.length <= 120 }
            ?.trim()

        return Link(url, name)
    }

    private fun extractUrl(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        URL_RE.find(raw)?.value?.let { return it }
        val decoded = runCatching { Uri.decode(raw) }.getOrNull()
        return decoded?.let { URL_RE.find(it)?.value }
    }

    private companion object {
        val URL_RE = Regex("""https?://[^\s"'<>]+""")
    }
}
