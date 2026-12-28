package com.juanluishg.suuntohealthsync.data

import android.net.Uri
import com.juanluishg.suuntohealthsync.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException

data class SuuntoTokenResponse(
    val accessToken: String,
    val refreshToken: String,
    val expiresAtMillis: Long
)

class SuuntoAuthClient(
    private val httpClient: OkHttpClient = OkHttpClient()
) {
    fun isConfigured(): Boolean {
        return BuildConfig.SUUNTO_SUBSCRIPTION_KEY.isNotBlank() &&
            BuildConfig.SUUNTO_CLIENT_ID.isNotBlank() &&
            BuildConfig.SUUNTO_CLIENT_SECRET.isNotBlank()
    }

    fun buildAuthorizeUri(): Uri {
        require(BuildConfig.SUUNTO_CLIENT_ID.isNotBlank()) {
            "Falta SUUNTO_CLIENT_ID en suunto.properties"
        }
        return Uri.parse(AUTHORIZE_URL).buildUpon()
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("client_id", BuildConfig.SUUNTO_CLIENT_ID)
            .appendQueryParameter("redirect_uri", BuildConfig.SUUNTO_REDIRECT_URI)
            .build()
    }

    suspend fun exchangeCodeForTokens(code: String): SuuntoTokenResponse =
        withContext(Dispatchers.IO) {
            require(code.isNotBlank()) { "Código OAuth vacío" }
            val form = FormBody.Builder()
                .add("grant_type", "authorization_code")
                .add("code", code)
                .add("redirect_uri", BuildConfig.SUUNTO_REDIRECT_URI)
                .build()
            requestToken(form)
        }

    suspend fun refreshAccessToken(refreshToken: String): SuuntoTokenResponse =
        withContext(Dispatchers.IO) {
            require(refreshToken.isNotBlank()) { "Falta refresh_token; inicia sesión de nuevo" }
            val form = FormBody.Builder()
                .add("grant_type", "refresh_token")
                .add("refresh_token", refreshToken)
                .build()
            requestToken(form)
        }

    suspend fun ensureValidAccessToken(store: TokenStore): String {
        val creds = store.load()
        val now = System.currentTimeMillis()
        val stillValid = creds.accessToken.isNotBlank() &&
            (creds.expiresAtMillis == 0L || creds.expiresAtMillis - now > EXPIRY_MARGIN_MS)

        if (stillValid) return creds.accessToken

        val refreshed = refreshAccessToken(creds.refreshToken)
        store.saveTokens(
            accessToken = refreshed.accessToken,
            refreshToken = refreshed.refreshToken.ifBlank { creds.refreshToken },
            expiresAtMillis = refreshed.expiresAtMillis
        )
        return refreshed.accessToken
    }

    private fun requestToken(form: FormBody): SuuntoTokenResponse {
        require(BuildConfig.SUUNTO_CLIENT_ID.isNotBlank() && BuildConfig.SUUNTO_CLIENT_SECRET.isNotBlank()) {
            "Faltan SUUNTO_CLIENT_ID o SUUNTO_CLIENT_SECRET en suunto.properties"
        }

        val basicAuth = Credentials.basic(
            BuildConfig.SUUNTO_CLIENT_ID,
            BuildConfig.SUUNTO_CLIENT_SECRET
        )
        val request = Request.Builder()
            .url(TOKEN_URL)
            .post(form)
            .addHeader("Authorization", basicAuth)
            .addHeader("Accept", "application/json")
            .build()

        httpClient.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException(
                    "Error OAuth Suunto: HTTP ${response.code}${if (body.isNotBlank()) " - ${body.take(200)}" else ""}"
                )
            }
            val json = JSONObject(body)
            val accessToken = json.optString("access_token")
            if (accessToken.isBlank()) {
                throw IOException("Respuesta OAuth sin access_token")
            }
            val refreshToken = json.optString("refresh_token", "")
            val expiresInSec = json.optLong("expires_in", 3600L)
            return SuuntoTokenResponse(
                accessToken = accessToken,
                refreshToken = refreshToken,
                expiresAtMillis = System.currentTimeMillis() + (expiresInSec * 1000L)
            )
        }
    }

    companion object {
        private const val AUTHORIZE_URL = "https://cloudapi-oauth.suunto.com/oauth/authorize"
        private const val TOKEN_URL = "https://cloudapi-oauth.suunto.com/oauth/token"
        private const val EXPIRY_MARGIN_MS = 60_000L
    }
}
