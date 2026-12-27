package dev.giga50.aro

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class Video(
    val id: String,
    val userId: String,
    val url: String,
    val caption: String,
    val username: String,
    val likes: Int
)

class Supabase(private val context: Context) {
    private val prefs = context.getSharedPreferences("aro_session", Context.MODE_PRIVATE)

    var token: String? = prefs.getString("token", null)
        private set

    var userId: String? = prefs.getString("uid", null)
        private set

    private val base = BuildConfig.SUPABASE_URL
    private val key = BuildConfig.SUPABASE_KEY

    private fun request(
        path: String,
        method: String = "GET",
        body: String? = null,
        extra: Map<String, String> = emptyMap()
    ): String {
        val connection = URL("$base$path").openConnection() as HttpURLConnection
        connection.requestMethod = method
        connection.connectTimeout = 20000
        connection.readTimeout = 20000
        connection.setRequestProperty("apikey", key)
        connection.setRequestProperty("Authorization", "Bearer ${token ?: key}")
        connection.setRequestProperty("Accept", "application/json")

        extra.forEach { (name, value) ->
            connection.setRequestProperty(name, value)
        }

        if (body != null) {
            connection.setRequestProperty("Content-Type", "application/json")
            connection.doOutput = true
            connection.outputStream.use {
                it.write(body.toByteArray(Charsets.UTF_8))
            }
        }

        val status = connection.responseCode
        val stream = if (status in 200..299) {
            connection.inputStream
        } else {
            connection.errorStream
        }
        val response = stream?.bufferedReader()?.use { it.readText() } ?: ""
        connection.disconnect()

        if (status !in 200..299) {
            throw IllegalStateException("HTTP $status: $response")
        }
        return response
    }

    fun signup(email: String, password: String): String {
        return request(
            "/auth/v1/signup",
            "POST",
            JSONObject()
                .put("email", email)
                .put("password", password)
                .toString()
        )
    }

    fun verify(email: String, otp: String): String {
        val response = JSONObject(
            request(
                "/auth/v1/verify",
                "POST",
                JSONObject()
                    .put("email", email)
                    .put("token", otp)
                    .put("type", "signup")
                    .toString()
            )
        )
        save(response)
        return "Почта подтверждена"
    }

    fun login(email: String, password: String): String {
        val response = JSONObject(
            request(
                "/auth/v1/token?grant_type=password",
                "POST",
                JSONObject()
                    .put("email", email)
                    .put("password", password)
                    .toString()
            )
        )
        save(response)
        return "Вход выполнен"
    }

    private fun save(response: JSONObject) {
        token = response.optString("access_token").takeIf { it.isNotBlank() }
        userId = response.optJSONObject("user")?.optString("id")

        prefs.edit()
            .putString("token", token)
            .putString("uid", userId)
            .apply()
    }

    fun logout() {
        token = null
        userId = null
        prefs.edit().clear().apply()
    }

    /*
     * Do not embed aro_profiles or aro_likes in this request.
     * PostgREST currently reports PGRST201 / HTTP 300 for that
     * relationship query. Fetch the video rows directly so the feed loads.
     */
    fun feed(): List<Video> {
        val response = JSONArray(
            request(
                "/rest/v1/aro_videos?select=id,user_id,video_url,caption&order=created_at.desc&limit=50"
            )
        )

        return (0 until response.length()).mapNotNull { index ->
            val item = response.optJSONObject(index) ?: return@mapNotNull null

            Video(
                id = item.optString("id"),
                userId = item.optString("user_id"),
                url = item.optString("video_url"),
                caption = item.optString("caption"),
                username = "user",
                likes = 0
            )
        }
    }

    fun uploadVideo(
        bytes: ByteArray,
        caption: String,
        mime: String = "video/mp4"
    ): String {
        val uid = userId ?: error("Сначала войди в аккаунт")
        require(bytes.size <= 5 * 1024 * 1024) {
            "Файл больше 5 МБ. Сначала сожми видео."
        }

        val path = "$uid/${System.currentTimeMillis()}.mp4"
        val connection = URL(
            "$base/storage/v1/object/aro-videos/$path"
        ).openConnection() as HttpURLConnection

        connection.requestMethod = "POST"
        connection.doOutput = true
        connection.connectTimeout = 30000
        connection.readTimeout = 60000
        connection.setRequestProperty("apikey", key)
        connection.setRequestProperty("Authorization", "Bearer ${token ?: key}")
        connection.setRequestProperty("Content-Type", mime)
        connection.setRequestProperty("x-upsert", "false")

        connection.outputStream.use { it.write(bytes) }

        val status = connection.responseCode
        val response = (
            if (status in 200..299) connection.inputStream
            else connection.errorStream
        )?.bufferedReader()?.use { it.readText() } ?: ""

        connection.disconnect()

        if (status !in 200..299) {
            error("Storage HTTP $status: $response")
        }

        val publicUrl = "$base/storage/v1/object/public/aro-videos/$path"
        val row = JSONObject()
            .put("user_id", uid)
            .put("storage_path", path)
            .put("video_url", publicUrl)
            .put("caption", caption)

        request(
            "/rest/v1/aro_videos",
            "POST",
            row.toString(),
            mapOf("Prefer" to "return=minimal")
        )

        return "Видео опубликовано"
    }

    fun toggleLike(videoId: String, liked: Boolean) {
        val uid = userId ?: error("Войди в аккаунт")

        if (liked) {
            request(
                "/rest/v1/aro_likes",
                "POST",
                JSONObject()
                    .put("video_id", videoId)
                    .put("user_id", uid)
                    .toString(),
                mapOf("Prefer" to "return=minimal")
            )
        } else {
            request(
                "/rest/v1/aro_likes?video_id=eq.${enc(videoId)}&user_id=eq.${enc(uid)}",
                "DELETE"
            )
        }
    }

    fun comments(videoId: String): String {
        return request(
            "/rest/v1/aro_comments?select=body,created_at&video_id=eq.${enc(videoId)}&order=created_at.asc"
        )
    }

    fun addComment(videoId: String, body: String) {
        val uid = userId ?: error("Войди в аккаунт")
        request(
            "/rest/v1/aro_comments",
            "POST",
            JSONObject()
                .put("video_id", videoId)
                .put("user_id", uid)
                .put("body", body)
                .toString(),
            mapOf("Prefer" to "return=minimal")
        )
    }

    private fun enc(value: String): String {
        return URLEncoder.encode(value, "UTF-8")
    }
}
