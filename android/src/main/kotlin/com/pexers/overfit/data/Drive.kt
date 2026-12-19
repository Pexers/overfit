package com.pexers.overfit.data

import android.accounts.Account
import android.app.Activity
import android.content.Context
import android.util.Log
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID

class DriveAuthException : IOException("Sign in to Google Drive again.")

/**
 * Multi-file Google Drive appDataFolder client (scope drive.appdata).
 * Stores overfit.json + quarterly history shards (overfit-history-YYYY-Q#.json, max 40 files / 10 years).
 */
class Drive(
    private val token: String,
    private val filesUrl: String = FILES,
    private val uploadUrl: String = UPLOAD,
) {
    /** Lists all non-trashed files in appDataFolder (oldest first so concurrent creations converge). */
    suspend fun listFiles(): Map<String, String> = withContext(Dispatchers.IO) {
        val result = LinkedHashMap<String, String>()
        var pageToken: String? = null
        do {
            val query = buildString {
                append(filesUrl)
                append("?spaces=appDataFolder&q=trashed%3Dfalse&fields=nextPageToken,files(id,name)&orderBy=createdTime&pageSize=100")
                if (!pageToken.isNullOrEmpty()) {
                    append("&pageToken=")
                    append(URLEncoder.encode(pageToken, "UTF-8"))
                }
            }
            val json = call(query, "GET") { JSONObject(it) } ?: break
            val files = json.optJSONArray("files") ?: JSONArray()
            for (i in 0 until files.length()) {
                val obj = files.getJSONObject(i)
                val name = obj.getString("name")
                if (name !in result) result[name] = obj.getString("id")
            }
            pageToken = json.optString("nextPageToken").ifEmpty { null }
        } while (pageToken != null)
        result
    }

    suspend fun downloadText(fileId: String): String? = withContext(Dispatchers.IO) {
        call("$filesUrl/$fileId?alt=media", "GET") { it }
    }

    suspend fun writeText(fileName: String, existingId: String?, text: String): String = withContext(Dispatchers.IO) {
        if (existingId != null) {
            // POST + X-HTTP-Method-Override: PATCH is officially supported by Google Drive v3
            // and works uniformly across Android and JVM HttpURLConnection implementations.
            val ok = call(
                url = "$uploadUrl/$existingId?uploadType=media",
                method = "POST",
                contentType = JSON_CONTENT_TYPE,
                body = text.toByteArray(Charsets.UTF_8),
                extraHeaders = mapOf("X-HTTP-Method-Override" to "PATCH"),
            ) { existingId }
            if (ok != null) return@withContext ok
        }
        val boundary = "overfit_${UUID.randomUUID()}"
        val metadata = JSONObject()
            .put("name", fileName)
            .put("parents", JSONArray().put("appDataFolder"))
            .toString()
        val payload = buildString {
            append("--").append(boundary).append("\r\n")
            append("Content-Type: ").append(JSON_CONTENT_TYPE).append("\r\n\r\n")
            append(metadata).append("\r\n")
            append("--").append(boundary).append("\r\n")
            append("Content-Type: ").append(JSON_CONTENT_TYPE).append("\r\n\r\n")
            append(text).append("\r\n")
            append("--").append(boundary).append("--\r\n")
        }.toByteArray(Charsets.UTF_8)
        call(
            url = "$uploadUrl?uploadType=multipart&fields=id",
            method = "POST",
            contentType = "multipart/related; boundary=$boundary",
            body = payload,
        ) {
            JSONObject(it).getString("id")
        } ?: throw IOException("Google Drive sync failed.")
    }

    suspend fun deleteFile(fileId: String): Unit = withContext(Dispatchers.IO) {
        call("$filesUrl/$fileId", "DELETE") { Unit }
    }

    private fun <T> call(
        url: String,
        method: String,
        contentType: String? = null,
        body: ByteArray? = null,
        extraHeaders: Map<String, String> = emptyMap(),
        read: (String) -> T,
    ): T? {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            useCaches = false
            setRequestProperty("Authorization", "Bearer $token")
            if (contentType != null) setRequestProperty("Content-Type", contentType)
            for ((k, v) in extraHeaders) setRequestProperty(k, v)
            if (body != null) {
                doOutput = true
                setFixedLengthStreamingMode(body.size)
            }
        }
        if (body != null) {
            conn.outputStream.use { it.write(body) }
        }
        val code = conn.responseCode
        return when {
            code == 401 -> {
                conn.errorStream?.close()
                throw DriveAuthException()
            }
            code == 404 -> {
                conn.errorStream?.close()
                null
            }
            code !in 200..299 -> {
                conn.errorStream?.close()
                Log.w(TAG, "Drive request failed: HTTP $code")
                throw IOException("Google Drive sync failed.")
            }
            else -> {
                val text = if (code == 204) {
                    conn.inputStream?.close()
                    ""
                } else {
                    conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                }
                read(text)
            }
        }
    }

    companion object {
        private const val TAG = "Overfit"
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 30_000
        private const val FILES = "https://www.googleapis.com/drive/v3/files"
        private const val UPLOAD = "https://www.googleapis.com/upload/drive/v3/files"
        private const val JSON_CONTENT_TYPE = "application/json; charset=utf-8"
        private val SCOPES = listOf(Scope("https://www.googleapis.com/auth/drive.appdata"))

        private fun request(account: String? = null): AuthorizationRequest = AuthorizationRequest.builder()
            .setRequestedScopes(SCOPES)
            .apply { if (!account.isNullOrBlank()) setAccount(Account(account, "com.google")) }
            .build()

        suspend fun authorize(activity: Activity, account: String? = null): AuthorizationResult =
            Identity.getAuthorizationClient(activity).authorize(request(account)).await()

        suspend fun token(context: Context, account: String? = null): String? {
            val result = try {
                Identity.getAuthorizationClient(context).authorize(request(account)).await()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                throw e
            } catch (e: Exception) {
                throw IOException(e)
            }
            return if (result.hasResolution()) null else result.accessToken
        }

        fun authError(error: Throwable?): String {
            if (error is ApiException) {
                Log.w(TAG, "Drive authorization failed: code=${error.statusCode}", error)
            } else if (error != null) {
                Log.w(TAG, "Drive authorization failed", error)
            }
            return when {
                error !is ApiException -> "Couldn’t connect to Google Drive."
                error.statusCode == CommonStatusCodes.NETWORK_ERROR ->
                    "Couldn’t reach Google. Check your connection and try again."
                error.statusCode == CommonStatusCodes.CANCELED ->
                    "Google Drive sign-in was canceled."
                else -> "Couldn’t connect to Google Drive. Please try again."
            }
        }
    }
}
