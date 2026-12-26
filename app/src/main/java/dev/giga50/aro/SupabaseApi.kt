package dev.giga50.aro

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class AroVideo(
    val id: String,
    val caption: String,
    val videoUrl: String,
    val username: String
)

class SupabaseApi(private val context: Context) {
    private val base = BuildConfig.SUPABASE_URL
    private val key = BuildConfig.SUPABASE_KEY

    private fun request(
        method: String,
        path: String,
        body: ByteArray? = null,
        token: String? = null,
        contentType: String = "application/json",
        extraHeaders: Map<String, String> = emptyMap()
    ): String {
        val conn = (URL("$base$path").openConnection() as HttpURLConnection)
        try {
            conn.requestMethod = method
            conn.connectTimeout = 20000
            conn.readTimeout = 30000
            conn.setRequestProperty("apikey", key)
            conn.setRequestProperty("Accept", "application/json")
            if (token != null) conn.setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", contentType)
                body.let { conn.outputStream.use { out -> out.write(it) } }
            }
            extraHeaders.forEach { (k, v) -> conn.setRequestProperty(k, v) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val response = stream?.use { BufferedReader(InputStreamReader(it)).readText() } ?: ""
            if (code !in 200..299) {
                val message = try {
                    JSONObject(response).optString("msg",
                        JSONObject(response).optString("message",
                            JSONObject(response).optString("error_description", response)))
                } catch (_: Exception) { response }
                throw Exception("HTTP $code: $message")
            }
            return response
        } finally {
            conn.disconnect()
        }
    }

    suspend fun signUp(email: String, password: String) = withContext(Dispatchers.IO) {
        val body = JSONObject().put("email", email).put("password", password)
        request("POST", "/auth/v1/signup", body.toString().toByteArray())
    }

    suspend fun verifyEmail(email: String, code: String) = withContext(Dispatchers.IO) {
        val body = JSONObject().put("email", email).put("token", code).put("type", "signup")
        request("POST", "/auth/v1/verify", body.toString().toByteArray())
    }

    suspend fun signIn(email: String, password: String): JSONObject = withContext(Dispatchers.IO) {
        val encoded = URLEncoder.encode("password", "UTF-8")
        val body = JSONObject().put("email", email).put("password", password)
        JSONObject(request("POST", "/auth/v1/token?grant_type=$encoded", body.toString().toByteArray()))
    }

    suspend fun saveProfile(token: String, userId: String, email: String) = withContext(Dispatchers.IO) {
        val raw = email.substringBefore("@").lowercase().replace(Regex("[^a-z0-9_]"), "_")
        val username = (raw.ifBlank { "user" }).take(20) + "_" + userId.take(6)
        val body = JSONArray().put(
            JSONObject().put("id", userId).put("username", username).put("display_name", raw)
        )
        request(
            "POST",
            "/rest/v1/aro_profiles?on_conflict=id",
            body.toString().toByteArray(),
            token,
            extraHeaders = mapOf("Prefer" to "resolution=merge-duplicates,return=minimal")
        )
    }

    suspend fun loadFeed(token: String?): List<AroVideo> = withContext(Dispatchers.IO) {
        val result = request(
            "GET",
            "/rest/v1/aro_videos?select=id,caption,video_url&order=created_at.desc&limit=50",
            token = token
        )
        val arr = JSONArray(result)
        buildList {
            for (i in 0 until arr.length()) {
                val item = arr.getJSONObject(i)
                add(
                    AroVideo(
                        id = item.optString("id"),
                        caption = item.optString("caption"),
                        videoUrl = item.optString("video_url"),
                        username = "ARO user"
                    )
                )
            }
        }
    }

    suspend fun uploadVideo(uri: Uri, caption: String, token: String, userId: String) = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val name = queryName(uri) ?: "video.mp4"
        val mime = resolver.getType(uri) ?: "video/mp4"
        val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw Exception("Не удалось прочитать видео")
        if (bytes.size > 5 * 1024 * 1024) {
            throw Exception("Файл больше 5 МБ. В этой версии сжатие ещё не добавлено.")
        }
        if (!mime.startsWith("video/")) throw Exception("Выбери видеофайл")
        val ext = name.substringAfterLast('.', "mp4").lowercase().take(8)
        val path = "$userId/${UUID.randomUUID()}.$ext"
        val safePath = path.split("/").joinToString("/") { URLEncoder.encode(it, "UTF-8") }
        request(
            "POST",
            "/storage/v1/object/aro-videos/$safePath",
            bytes,
            token,
            mime,
            mapOf("x-upsert" to "false")
        )
        val publicUrl = "$base/storage/v1/object/public/aro-videos/$path"
        val row = JSONArray().put(
            JSONObject()
                .put("user_id", userId)
                .put("storage_path", path)
                .put("video_url", publicUrl)
                .put("caption", caption)
        )
        request(
            "POST",
            "/rest/v1/aro_videos",
            row.toString().toByteArray(),
            token,
            extraHeaders = mapOf("Prefer" to "return=minimal")
        )
    }

    private fun queryName(uri: Uri): String? {
        return context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    }
}
