package com.juanluishg.suuntohealthsync.data

import android.content.Context
import com.juanluishg.suuntohealthsync.BuildConfig

data class SuuntoCredentials(
    val baseUrl: String,
    val accessToken: String,
    val refreshToken: String,
    val expiresAtMillis: Long,
    val subscriptionKey: String
)

class TokenStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun saveTokens(accessToken: String, refreshToken: String, expiresAtMillis: Long) {
        prefs.edit()
            .putString(KEY_ACCESS_TOKEN, accessToken.trim())
            .putString(KEY_REFRESH_TOKEN, refreshToken.trim())
            .putLong(KEY_EXPIRES_AT, expiresAtMillis)
            .apply()
    }

    fun clearTokens() {
        prefs.edit()
            .remove(KEY_ACCESS_TOKEN)
            .remove(KEY_REFRESH_TOKEN)
            .remove(KEY_EXPIRES_AT)
            .apply()
    }

    fun isLoggedIn(): Boolean = !prefs.getString(KEY_ACCESS_TOKEN, "").isNullOrBlank()

    fun load(): SuuntoCredentials {
        return SuuntoCredentials(
            baseUrl = BuildConfig.SUUNTO_BASE_URL.ifBlank { "https://cloudapi.suunto.com" },
            accessToken = prefs.getString(KEY_ACCESS_TOKEN, "") ?: "",
            refreshToken = prefs.getString(KEY_REFRESH_TOKEN, "") ?: "",
            expiresAtMillis = prefs.getLong(KEY_EXPIRES_AT, 0L),
            subscriptionKey = BuildConfig.SUUNTO_SUBSCRIPTION_KEY
        )
    }

    fun saveLastSyncStatus(message: String) {
        prefs.edit().putString(KEY_LAST_SYNC_STATUS, message).apply()
    }

    fun loadLastSyncStatus(): String? = prefs.getString(KEY_LAST_SYNC_STATUS, null)

    companion object {
        const val PREFS_NAME = "suunto_prefs"
        const val KEY_ACCESS_TOKEN = "access_token"
        const val KEY_REFRESH_TOKEN = "refresh_token"
        const val KEY_EXPIRES_AT = "expires_at"
        const val KEY_LAST_SYNC_STATUS = "last_sync_status"
    }
}
