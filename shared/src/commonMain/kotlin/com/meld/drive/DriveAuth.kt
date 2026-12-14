package com.meld.drive

import io.ktor.client.HttpClient
import io.ktor.client.request.forms.submitForm
import io.ktor.client.statement.bodyAsText
import io.ktor.http.Parameters
import io.ktor.http.URLBuilder
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlin.random.Random

/**
 * Persisted credentials + OAuth token storage for the user's BYO Google Cloud OAuth Desktop client.
 */
interface DriveTokenStorage {
    var clientId: String
    var clientSecret: String
    var accessToken: String
    var refreshToken: String
    var expiresAtMs: Long
    var accountEmail: String
}

/**
 * Manages BYO Google Drive OAuth2 sign-in (loopback redirect) and thread-safe token refresh.
 */
class DriveAuth(
    private val http: HttpClient,
    private val api: DriveApi,
    private val storage: DriveTokenStorage,
    private val now: () -> Long,
    private val json: Json = Json { ignoreUnknownKeys = true },
) {
    private val refreshLock = Mutex()
    private val mutableState = MutableStateFlow(initialState())
    val state: StateFlow<DriveConnectionState> = mutableState.asStateFlow()

    val clientId: String get() = storage.clientId
    val clientSecret: String get() = storage.clientSecret

    private fun initialState(): DriveConnectionState =
        if (storage.refreshToken.isNotBlank() || storage.accessToken.isNotBlank()) {
            DriveConnectionState.Connected(storage.accountEmail.ifBlank { null })
        } else {
            DriveConnectionState.Disconnected
        }

    fun saveCredentials(
        clientId: String,
        clientSecret: String,
    ) {
        storage.clientId = clientId.trim()
        storage.clientSecret = clientSecret.trim()
    }

    /**
     * Starts a local loopback listener, opens [openBrowser] with the Google consent URL,
     * waits for the authorization code, exchanges it for tokens, and records the account email.
     */
    suspend fun signIn(openBrowser: (String) -> Unit): Result<String?> =
        runCatching {
            val cid = storage.clientId.trim()
            val secret = storage.clientSecret.trim()
            require(cid.isNotBlank()) { "Client ID is required" }

            val loopback = startDriveLoopbackServer() ?: error("Loopback OAuth is not supported on this platform")
            val oauthState = generateState()
            val authUrl = buildAuthUrl(clientId = cid, redirectUri = loopback.redirectUri, state = oauthState)

            mutableState.value = DriveConnectionState.Connecting
            try {
                openBrowser(authUrl)
                val code = loopback.awaitCode(expectedState = oauthState)
                val tokens = exchangeCode(cid, secret, code, loopback.redirectUri)
                storage.accessToken = tokens.accessToken
                if (!tokens.refreshToken.isNullOrBlank()) {
                    storage.refreshToken = tokens.refreshToken
                }
                storage.expiresAtMs = tokens.expiresAtMs
                val email = runCatching { api.accountEmail(tokens.accessToken) }.getOrNull()
                storage.accountEmail = email.orEmpty()
                mutableState.value = DriveConnectionState.Connected(email)
                email
            } catch (e: CancellationException) {
                loopback.close()
                mutableState.value = initialState()
                throw e
            } catch (e: Exception) {
                loopback.close()
                mutableState.value = DriveConnectionState.Failed(e.message ?: "Sign-in failed")
                throw e
            }
        }

    /**
     * Returns a currently valid access token, refreshing with the stored refresh token when
     * within [REFRESH_MARGIN_MS] of expiry. Returns null if not signed in or refresh fails.
     */
    suspend fun validAccessToken(): DriveAccessToken? =
        refreshLock.withLock {
            val current = storage.accessToken
            val expiresAt = storage.expiresAtMs
            if (current.isNotBlank() && expiresAt - now() > REFRESH_MARGIN_MS) {
                return@withLock DriveAccessToken(current, expiresAt)
            }
            val refresh = storage.refreshToken
            val cid = storage.clientId.trim()
            if (refresh.isBlank() || cid.isBlank()) {
                return@withLock current.takeIf(String::isNotBlank)?.let { DriveAccessToken(it, expiresAt) }
            }
            val refreshed =
                try {
                    refreshAccessToken(cid, storage.clientSecret.trim(), refresh)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    mutableState.value = DriveConnectionState.Failed(e.message ?: "Token refresh failed")
                    return@withLock null
                }
            storage.accessToken = refreshed.accessToken
            storage.expiresAtMs = refreshed.expiresAtMs
            if (mutableState.value !is DriveConnectionState.Connected) {
                mutableState.value = DriveConnectionState.Connected(storage.accountEmail.ifBlank { null })
            }
            DriveAccessToken(refreshed.accessToken, refreshed.expiresAtMs)
        }

    fun disconnect() {
        storage.accessToken = ""
        storage.refreshToken = ""
        storage.expiresAtMs = 0L
        storage.accountEmail = ""
        mutableState.value = DriveConnectionState.Disconnected
    }

    private data class TokenResponse(
        val accessToken: String,
        val refreshToken: String?,
        val expiresAtMs: Long,
    )

    private suspend fun exchangeCode(
        clientId: String,
        clientSecret: String,
        code: String,
        redirectUri: String,
    ): TokenResponse {
        val response =
            http.submitForm(
                url = TOKEN_URL,
                formParameters =
                    Parameters.build {
                        append("code", code)
                        append("client_id", clientId)
                        if (clientSecret.isNotBlank()) append("client_secret", clientSecret)
                        append("redirect_uri", redirectUri)
                        append("grant_type", "authorization_code")
                    },
            )
        return parseTokenResponse(response.status.isSuccess(), response.bodyAsText())
    }

    private suspend fun refreshAccessToken(
        clientId: String,
        clientSecret: String,
        refreshToken: String,
    ): TokenResponse {
        val response =
            http.submitForm(
                url = TOKEN_URL,
                formParameters =
                    Parameters.build {
                        append("client_id", clientId)
                        if (clientSecret.isNotBlank()) append("client_secret", clientSecret)
                        append("refresh_token", refreshToken)
                        append("grant_type", "refresh_token")
                    },
            )
        return parseTokenResponse(response.status.isSuccess(), response.bodyAsText())
    }

    private fun parseTokenResponse(
        success: Boolean,
        body: String,
    ): TokenResponse {
        val root = json.parseToJsonElement(body) as? JsonObject
        if (!success || root == null) {
            val err = root?.str("error_description") ?: root?.str("error") ?: "OAuth token request failed"
            throw IllegalStateException(err)
        }
        val access = root.str("access_token")?.takeIf(String::isNotBlank) ?: error("Missing access_token")
        val refresh = root.str("refresh_token")?.takeIf(String::isNotBlank)
        val expiresInSec = root.long("expires_in") ?: 3600L
        return TokenResponse(
            accessToken = access,
            refreshToken = refresh,
            expiresAtMs = now() + expiresInSec * 1000L,
        )
    }

    private fun generateState(): String =
        buildString(24) {
            val chars = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
            repeat(24) { append(chars[Random.nextInt(chars.length)]) }
        }

    private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.long(key: String): Long? = (this[key] as? JsonPrimitive)?.longOrNull

    companion object {
        const val AUTH_URL = "https://accounts.google.com/o/oauth2/v2/auth"
        const val TOKEN_URL = "https://oauth2.googleapis.com/token"
        const val DRIVE_READONLY_SCOPE = "https://www.googleapis.com/auth/drive.readonly"
        private const val REFRESH_MARGIN_MS = 60_000L

        fun buildAuthUrl(
            clientId: String,
            redirectUri: String,
            state: String,
        ): String =
            URLBuilder(AUTH_URL)
                .apply {
                    parameters.append("client_id", clientId)
                    parameters.append("redirect_uri", redirectUri)
                    parameters.append("response_type", "code")
                    parameters.append("scope", DRIVE_READONLY_SCOPE)
                    parameters.append("access_type", "offline")
                    parameters.append("prompt", "consent")
                    parameters.append("state", state)
                }.buildString()
    }
}
