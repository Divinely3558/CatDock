package com.catdock.idmbridge

import android.content.Context

/**
 * 桥接本地配置：服务器地址、AUTH_KEY、账号、令牌。
 * 存在应用私有 SharedPreferences 中，仅本应用可读；卸载即清除。
 */
class BridgeConfig(context: Context) {

    private val prefs = context.getSharedPreferences("bridge", Context.MODE_PRIVATE)

    var baseUrl: String
        get() = prefs.getString(KEY_BASE_URL, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_BASE_URL, value.trim()).apply()

    var authKey: String
        get() = prefs.getString(KEY_AUTH_KEY, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_AUTH_KEY, value.trim()).apply()

    var user: String
        get() = prefs.getString(KEY_USER, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_USER, value.trim()).apply()

    var password: String
        get() = prefs.getString(KEY_PASSWORD, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_PASSWORD, value).apply()

    var trustAllCerts: Boolean
        get() = prefs.getBoolean(KEY_TRUST_ALL, false)
        set(value) = prefs.edit().putBoolean(KEY_TRUST_ALL, value).apply()

    var token: String
        get() = prefs.getString(KEY_TOKEN, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_TOKEN, value).apply()

    var tokenExpireAt: Long
        get() = prefs.getLong(KEY_TOKEN_EXPIRE, 0L)
        set(value) = prefs.edit().putLong(KEY_TOKEN_EXPIRE, value).apply()

    /** 服务器与账号信息是否齐全 */
    fun hasCredentials(): Boolean =
        baseUrl.isNotBlank() && authKey.isNotBlank() && user.isNotBlank() && password.isNotBlank()

    /** 令牌是否仍可用（预留 60 秒余量） */
    fun hasFreshToken(): Boolean =
        token.isNotBlank() && System.currentTimeMillis() < tokenExpireAt - 60_000L

    fun clearToken() {
        token = ""
        tokenExpireAt = 0L
    }

    private companion object {
        const val KEY_BASE_URL = "baseUrl"
        const val KEY_AUTH_KEY = "authKey"
        const val KEY_USER = "user"
        const val KEY_PASSWORD = "password"
        const val KEY_TRUST_ALL = "trustAll"
        const val KEY_TOKEN = "token"
        const val KEY_TOKEN_EXPIRE = "tokenExpireAt"
    }
}
