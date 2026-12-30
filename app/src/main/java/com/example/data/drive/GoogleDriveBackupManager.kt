package com.example.data.drive

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Base64
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.TimeUnit

data class DriveBackupFile(
    val id: String,
    val name: String,
    val modifiedTime: String,
    val sizeBytes: Long
)

data class DriveAuthSession(
    val accessToken: String,
    val accountEmail: String?,
    val expiresAtMillis: Long
)

sealed interface DriveResult<out T> {
    data class Success<T>(val value: T) : DriveResult<T>
    data class Error(val message: String) : DriveResult<Nothing>
}

/**
 * Genuine Google Drive REST v3 backup manager using app-private `appDataFolder` storage
 * and RFC 8252 OAuth 2.0 + PKCE (S256).
 *
 * Security design:
 * - Zero hardcoded OAuth client secrets or tokens in source code.
 * - Client ID is read from BuildConfig.GOOGLE_OAUTH_CLIENT_ID (configured via Secrets panel / .env).
 * - Access tokens are kept only in volatile memory for the active session and never logged.
 * - Scope is strictly limited to `drive.appdata` (hidden app-specific folder only) and `openid email`.
 */
class GoogleDriveBackupManager(
    private val context: Context
) {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var pendingCodeVerifier: String? = null

    @Volatile
    private var pendingState: String? = null

    @Volatile
    private var activeSession: DriveAuthSession? = null

    val clientId: String
        get() = runCatching { BuildConfig.GOOGLE_OAUTH_CLIENT_ID.trim().trim('"') }.getOrDefault("")

    val isConfigured: Boolean
        get() = clientId.isNotEmpty()

    val isConnected: Boolean
        get() = activeSession?.let { it.expiresAtMillis > System.currentTimeMillis() + 30_000L } == true

    val connectedEmail: String?
        get() = activeSession?.accountEmail

    fun createAuthorizationIntent(): DriveResult<Intent> {
        if (!isConfigured) {
            return DriveResult.Error(
                "Google OAuth Client ID is not configured. Add GOOGLE_OAUTH_CLIENT_ID in AI Studio Secrets after creating an Android/Web OAuth client in Google Cloud Console."
            )
        }
        val verifier = generateCodeVerifier()
        val challenge = generateCodeChallenge(verifier)
        val state = generateRandomState()
        pendingCodeVerifier = verifier
        pendingState = state

        val authUri = Uri.Builder()
            .scheme("https")
            .authority("accounts.google.com")
            .path("/o/oauth2/v2/auth")
            .appendQueryParameter("client_id", clientId)
            .appendQueryParameter("redirect_uri", REDIRECT_URI)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("scope", OAUTH_SCOPES)
            .appendQueryParameter("code_challenge", challenge)
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("state", state)
            .appendQueryParameter("access_type", "online")
            .appendQueryParameter("prompt", "select_account")
            .build()

        return DriveResult.Success(Intent(Intent.ACTION_VIEW, authUri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }

    suspend fun handleOAuthRedirect(uri: Uri): DriveResult<DriveAuthSession> = withContext(Dispatchers.IO) {
        if (uri.scheme != REDIRECT_SCHEME || uri.host != REDIRECT_HOST) {
            return@withContext DriveResult.Error("Ignored unrelated redirect URI.")
        }
        val error = uri.getQueryParameter("error")
        if (!error.isNullOrBlank()) {
            clearPendingAuth()
            return@withContext DriveResult.Error("Google authorization was cancelled or denied ($error).")
        }
        val returnedState = uri.getQueryParameter("state")
        val expectedState = pendingState
        if (expectedState.isNullOrBlank() || returnedState != expectedState) {
            clearPendingAuth()
            return@withContext DriveResult.Error("OAuth state validation failed. Please try connecting again.")
        }
        val code = uri.getQueryParameter("code")
        val verifier = pendingCodeVerifier
        clearPendingAuth()
        if (code.isNullOrBlank() || verifier.isNullOrBlank()) {
            return@withContext DriveResult.Error("Missing authorization code from Google redirect.")
        }

        val formBody = buildString {
            append("client_id=").append(Uri.encode(clientId))
            append("&code=").append(Uri.encode(code))
            append("&code_verifier=").append(Uri.encode(verifier))
            append("&grant_type=authorization_code")
            append("&redirect_uri=").append(Uri.encode(REDIRECT_URI))
        }.toRequestBody("application/x-www-form-urlencoded".toMediaType())

        val request = Request.Builder()
            .url("https://oauth2.googleapis.com/token")
            .post(formBody)
            .build()

        return@withContext try {
            httpClient.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@use DriveResult.Error("Token exchange failed (HTTP ${response.code}). Verify OAuth Client ID and redirect URI.")
                }
                val json = JSONObject(raw)
                val accessToken = json.optString("access_token", "")
                val expiresIn = json.optLong("expires_in", 3600L)
                if (accessToken.isBlank()) {
                    return@use DriveResult.Error("Google did not return an access token.")
                }
                val email = fetchUserEmail(accessToken)
                val session = DriveAuthSession(
                    accessToken = accessToken,
                    accountEmail = email,
                    expiresAtMillis = System.currentTimeMillis() + expiresIn * 1000L
                )
                activeSession = session
                DriveResult.Success(session)
            }
        } catch (e: Exception) {
            DriveResult.Error("Network error while connecting to Google: ${e.message ?: "unknown error"}")
        }
    }

    fun disconnect() {
        activeSession = null
        clearPendingAuth()
    }

    suspend fun uploadBackupJson(jsonPayload: String, fileName: String): DriveResult<DriveBackupFile> =
        withContext(Dispatchers.IO) {
            val session = activeSession?.takeIf { it.expiresAtMillis > System.currentTimeMillis() + 30_000L }
                ?: return@withContext DriveResult.Error("Connect your Google account before uploading a backup.")

            val boundary = "nyto_boundary_${System.currentTimeMillis()}"
            val metadata = JSONObject().apply {
                put("name", fileName)
                put("mimeType", "application/json")
                put("parents", JSONArray().put("appDataFolder"))
            }.toString()

            val multipartBody = buildString {
                append("--").append(boundary).append("\r\n")
                append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
                append(metadata).append("\r\n")
                append("--").append(boundary).append("\r\n")
                append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
                append(jsonPayload).append("\r\n")
                append("--").append(boundary).append("--\r\n")
            }.toRequestBody("multipart/related; boundary=$boundary".toMediaType())

            val request = Request.Builder()
                .url("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,name,modifiedTime,size")
                .header("Authorization", "Bearer ${session.accessToken}")
                .post(multipartBody)
                .build()

            return@withContext try {
                httpClient.newCall(request).execute().use { response ->
                    val raw = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        return@use DriveResult.Error("Google Drive upload failed (HTTP ${response.code}).")
                    }
                    val obj = JSONObject(raw)
                    DriveResult.Success(
                        DriveBackupFile(
                            id = obj.optString("id"),
                            name = obj.optString("name", fileName),
                            modifiedTime = obj.optString("modifiedTime", ""),
                            sizeBytes = obj.optString("size", "0").toLongOrNull() ?: jsonPayload.toByteArray().size.toLong()
                        )
                    )
                }
            } catch (e: Exception) {
                DriveResult.Error("Upload failed: ${e.message ?: "check your connection"}")
            }
        }

    suspend fun listBackups(): DriveResult<List<DriveBackupFile>> = withContext(Dispatchers.IO) {
        val session = activeSession?.takeIf { it.expiresAtMillis > System.currentTimeMillis() + 30_000L }
            ?: return@withContext DriveResult.Error("Connect your Google account to view Drive backups.")

        val url = Uri.Builder()
            .scheme("https")
            .authority("www.googleapis.com")
            .path("/drive/v3/files")
            .appendQueryParameter("spaces", "appDataFolder")
            .appendQueryParameter("fields", "files(id,name,modifiedTime,size)")
            .appendQueryParameter("orderBy", "modifiedTime desc")
            .appendQueryParameter("pageSize", "20")
            .build()
            .toString()

        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer ${session.accessToken}")
            .get()
            .build()

        return@withContext try {
            httpClient.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@use DriveResult.Error("Could not list Drive backups (HTTP ${response.code}).")
                }
                val files = JSONObject(raw).optJSONArray("files") ?: JSONArray()
                val result = buildList {
                    for (i in 0 until files.length()) {
                        val obj = files.optJSONObject(i) ?: continue
                        val id = obj.optString("id", "")
                        if (id.isNotBlank()) {
                            add(
                                DriveBackupFile(
                                    id = id,
                                    name = obj.optString("name", "nyto-backup.json"),
                                    modifiedTime = obj.optString("modifiedTime", ""),
                                    sizeBytes = obj.optString("size", "0").toLongOrNull() ?: 0L
                                )
                            )
                        }
                    }
                }
                DriveResult.Success(result)
            }
        } catch (e: Exception) {
            DriveResult.Error("Failed to fetch Drive backups: ${e.message ?: "offline"}")
        }
    }

    suspend fun downloadBackup(fileId: String): DriveResult<String> = withContext(Dispatchers.IO) {
        val session = activeSession?.takeIf { it.expiresAtMillis > System.currentTimeMillis() + 30_000L }
            ?: return@withContext DriveResult.Error("Connect your Google account before restoring.")

        val safeId = Uri.encode(fileId)
        val request = Request.Builder()
            .url("https://www.googleapis.com/drive/v3/files/$safeId?alt=media")
            .header("Authorization", "Bearer ${session.accessToken}")
            .get()
            .build()

        return@withContext try {
            httpClient.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@use DriveResult.Error("Failed to download backup (HTTP ${response.code}).")
                }
                DriveResult.Success(raw)
            }
        } catch (e: Exception) {
            DriveResult.Error("Download failed: ${e.message ?: "offline"}")
        }
    }

    private fun fetchUserEmail(accessToken: String): String? {
        return runCatching {
            val req = Request.Builder()
                .url("https://www.googleapis.com/oauth2/v3/userinfo")
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                JSONObject(resp.body?.string().orEmpty()).optString("email").ifBlank { null }
            }
        }.getOrNull()
    }

    private fun clearPendingAuth() {
        pendingCodeVerifier = null
        pendingState = null
    }

    private fun generateCodeVerifier(): String {
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }

    private fun generateCodeChallenge(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        return Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }

    private fun generateRandomState(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }

    companion object {
        const val REDIRECT_SCHEME = "com.aistudio.nyto.qkzvrm"
        const val REDIRECT_HOST = "oauth2callback"
        const val REDIRECT_URI = "$REDIRECT_SCHEME://$REDIRECT_HOST"
        const val OAUTH_SCOPES = "https://www.googleapis.com/auth/drive.appdata openid email"
    }
}
