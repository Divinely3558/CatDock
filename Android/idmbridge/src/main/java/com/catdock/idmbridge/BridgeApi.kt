package com.catdock.idmbridge

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom
import java.security.cert.X509Certificate
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

/** 认证失败（凭证错误 / 令牌失效） */
class AuthException(message: String) : Exception(message)

/** 其它投递失败 */
class ApiException(message: String) : Exception(message)

/** 直连 CatDock 服务端：登录换令牌 → 投递下载，行为与猫抓插件一致 */
object BridgeApi {

    /** 确保有可用令牌；没有或过期则用保存的账号重新登录 */
    fun ensureToken(cfg: BridgeConfig): String {
        if (cfg.hasFreshToken()) return cfg.token
        val resp = post(cfg, "login", JSONObject().apply {
            put("key", cfg.authKey)
            put("user", cfg.user)
            put("password", cfg.password)
        })
        if (!resp.optBoolean("success")) {
            throw AuthException(resp.optString("message", "登录失败"))
        }
        val data = resp.optJSONObject("data") ?: throw AuthException("登录响应不完整")
        val token = data.optString("token")
        if (token.isBlank()) throw AuthException("登录响应缺少令牌")
        cfg.token = token
        cfg.tokenExpireAt = System.currentTimeMillis() + data.optLong("expiresIn", 0L) * 1000L
        return token
    }

    /** 投递下载任务，返回给用户看的结果文案；旧令牌被拒时自动重登一次 */
    fun submit(cfg: BridgeConfig, url: String, name: String?): String {
        val hadToken = cfg.hasFreshToken()
        return try {
            submitOnce(cfg, url, name)
        } catch (e: AuthException) {
            if (!hadToken) throw e
            cfg.clearToken()
            submitOnce(cfg, url, name)
        }
    }

    private fun submitOnce(cfg: BridgeConfig, url: String, name: String?): String {
        val body = JSONObject().apply {
            put("url", url)
            if (!name.isNullOrBlank()) put("saveName", name)
        }
        val resp = post(cfg, "download", body, token = ensureToken(cfg))
        if (resp.optBoolean("duplicate")) return "任务已存在"
        if (!resp.optBoolean("success")) {
            throw ApiException(resp.optString("message", "投递失败"))
        }
        return resp.optString("message").ifBlank { "已加入下载队列" }
    }

    private fun post(cfg: BridgeConfig, path: String, body: JSONObject, token: String? = null): JSONObject {
        val base = baseOf(cfg.baseUrl)
        val conn = URL("$base/$path").openConnection() as HttpURLConnection
        if (conn is HttpsURLConnection && cfg.trustAllCerts) {
            conn.sslSocketFactory = trustAllContext().socketFactory
            conn.hostnameVerifier = javax.net.ssl.HostnameVerifier { _, _ -> true }
        }
        return try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 15_000
            conn.readTimeout = 30_000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            if (!token.isNullOrBlank()) conn.setRequestProperty("Authorization", "Bearer $token")
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }

            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val json = runCatching { JSONObject(text) }.getOrNull()
                ?: throw ApiException("服务端响应异常（HTTP $code）")

            if (code == 401 || code == 403) {
                cfg.clearToken()
                throw AuthException(json.optString("message", "登录已失效，请重新填写登录信息"))
            }
            if (code !in 200..299 && !json.optBoolean("success")) {
                throw ApiException(json.optString("message", "请求失败（HTTP $code）"))
            }
            json
        } finally {
            conn.disconnect()
        }
    }

    /** 允许直接粘贴 login.html / user.html / admin.html，自动截断到前缀地址 */
    private fun baseOf(raw: String): String {
        var base = raw.trim().substringBefore('?').substringBefore('#').trimEnd('/')
        val last = base.substringAfterLast('/').lowercase()
        if (last == "login.html" || last == "user.html" || last == "admin.html") {
            base = base.substringBeforeLast('/', "").trimEnd('/')
        }
        return base
    }

    private fun trustAllContext(): SSLContext = SSLContext.getInstance("TLS").apply {
        init(
            null,
            arrayOf<TrustManager>(object : X509TrustManager {
                override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) {}
                override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {}
                override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
            }),
            SecureRandom(),
        )
    }
}
