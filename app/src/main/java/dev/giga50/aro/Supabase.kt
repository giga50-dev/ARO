package dev.giga50.aro

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class Video(val id:String, val userId:String, val url:String, val caption:String, val username:String, val likes:Int)

class Supabase(private val context: Context) {
    private val prefs = context.getSharedPreferences("aro_session", Context.MODE_PRIVATE)
    var token: String? = prefs.getString("token", null)
        private set
    var userId: String? = prefs.getString("uid", null)
        private set
    private val base = BuildConfig.SUPABASE_URL
    private val key = BuildConfig.SUPABASE_KEY

    private fun request(path:String, method:String="GET", body:String?=null, extra:Map<String,String> = emptyMap()):String {
        val c = (URL("$base$path").openConnection() as HttpURLConnection)
        c.requestMethod = method
        c.connectTimeout = 20000
        c.readTimeout = 20000
        c.setRequestProperty("apikey", key)
        c.setRequestProperty("Authorization", "Bearer ${token ?: key}")
        c.setRequestProperty("Accept", "application/json")
        extra.forEach { (k,v) -> c.setRequestProperty(k,v) }
        if (body != null) {
            c.setRequestProperty("Content-Type", "application/json")
            c.doOutput = true
            c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        }
        val code=c.responseCode
        val stream=if(code in 200..299) c.inputStream else c.errorStream
        val result=stream?.bufferedReader()?.use { it.readText() } ?: ""
        c.disconnect()
        if(code !in 200..299) throw IllegalStateException("HTTP $code: $result")
        return result
    }
    fun signup(email:String,password:String) = request("/auth/v1/signup","POST",JSONObject().put("email",email).put("password",password).toString())
    fun verify(email:String,otp:String):String {
        val r=JSONObject(request("/auth/v1/verify","POST",JSONObject().put("email",email).put("token",otp).put("type","signup").toString()))
        save(r); return "Почта подтверждена"
    }
    fun login(email:String,password:String):String {
        val r=JSONObject(request("/auth/v1/token?grant_type=password","POST",JSONObject().put("email",email).put("password",password).toString()))
        save(r); return "Вход выполнен"
    }
    private fun save(r:JSONObject) {
        token=r.optString("access_token").takeIf{it.isNotBlank()}
        userId=r.optJSONObject("user")?.optString("id")
        prefs.edit().putString("token",token).putString("uid",userId).apply()
    }
    fun logout(){ token=null; userId=null; prefs.edit().clear().apply() }
    fun feed():List<Video> {
        val arr=JSONArray(request("/rest/v1/aro_videos?select=id,user_id,video_url,caption,aro_profiles(username),aro_likes(count)&order=created_at.desc&limit=50"))
        return (0 until arr.length()).mapNotNull { i ->
            val o=arr.optJSONObject(i) ?: return@mapNotNull null
            val profile=o.optJSONObject("aro_profiles")
            val likes=o.optJSONArray("aro_likes")
            Video(o.optString("id"),o.optString("user_id"),o.optString("video_url"),o.optString("caption"),profile?.optString("username") ?: "user",likes?.length() ?: 0)
        }
    }
    fun uploadVideo(bytes:ByteArray, caption:String, mime:String="video/mp4"):String {
        val uid=userId ?: error("Сначала войди в аккаунт")
        require(bytes.size <= 5*1024*1024) { "Файл больше 5 МБ. Сначала сожми видео." }
        val path="$uid/${System.currentTimeMillis()}.mp4"
        val c=URL("$base/storage/v1/object/aro-videos/$path").openConnection() as HttpURLConnection
        c.requestMethod="POST"; c.doOutput=true; c.connectTimeout=30000; c.readTimeout=60000
        c.setRequestProperty("apikey",key); c.setRequestProperty("Authorization","Bearer ${token ?: key}")
        c.setRequestProperty("Content-Type",mime); c.setRequestProperty("x-upsert","false")
        c.outputStream.use{it.write(bytes)}
        val code=c.responseCode
        val response=(if(code in 200..299)c.inputStream else c.errorStream)?.bufferedReader()?.use{it.readText()} ?: ""
        c.disconnect()
        if(code !in 200..299) error("Storage HTTP $code: $response")
        val publicUrl="$base/storage/v1/object/public/aro-videos/$path"
        val data=JSONObject().put("user_id",uid).put("storage_path",path).put("video_url",publicUrl).put("caption",caption)
        request("/rest/v1/aro_videos","POST",data.toString(),mapOf("Prefer" to "return=minimal"))
        return "Видео опубликовано"
    }
    fun toggleLike(videoId:String, liked:Boolean) {
        val uid=userId ?: error("Войди в аккаунт")
        if(liked) request("/rest/v1/aro_likes","POST",JSONObject().put("video_id",videoId).put("user_id",uid).toString(),mapOf("Prefer" to "return=minimal"))
        else request("/rest/v1/aro_likes?video_id=eq.${enc(videoId)}&user_id=eq.${enc(uid)}","DELETE")
    }
    fun comments(videoId:String):String = request("/rest/v1/aro_comments?select=body,created_at&video_id=eq.${enc(videoId)}&order=created_at.asc")
    fun addComment(videoId:String, body:String) {
        val uid=userId ?: error("Войди в аккаунт")
        request("/rest/v1/aro_comments","POST",JSONObject().put("video_id",videoId).put("user_id",uid).put("body",body).toString(),mapOf("Prefer" to "return=minimal"))
    }
    private fun enc(s:String)=URLEncoder.encode(s,"UTF-8")
}
