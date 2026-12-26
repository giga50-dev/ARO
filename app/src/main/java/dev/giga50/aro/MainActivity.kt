package dev.giga50.aro

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.json.JSONObject

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { AroApp() }
    }
}

@Composable
private fun AroApp() {
    val context = LocalContext.current
    val api = remember { SupabaseApi(context) }
    val prefs = remember { context.getSharedPreferences("aro_session", 0) }
    var token by remember { mutableStateOf(prefs.getString("token", null)) }
    var userId by remember { mutableStateOf(prefs.getString("user_id", null)) }
    var email by remember { mutableStateOf(prefs.getString("email", "") ?: "") }
    var password by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var caption by remember { mutableStateOf("") }
    var pendingUri by remember { mutableStateOf<Uri?>(null) }
    var needsCode by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("Добро пожаловать в ARO") }
    var videos by remember { mutableStateOf<List<AroVideo>>(emptyList()) }
    val scope = rememberCoroutineScope()

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        pendingUri = uri
        if (uri != null) message = "Видео выбрано. Добавь подпись и нажми «Опубликовать»."
    }

    fun refreshFeed() {
        scope.launch {
            busy = true
            try { videos = api.loadFeed(token) }
            catch (e: Exception) { message = e.message ?: "Не удалось загрузить ленту" }
            finally { busy = false }
        }
    }

    LaunchedEffect(token) { if (token != null) refreshFeed() }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Color(0xFFFF3158),
            background = Color(0xFF09090D),
            surface = Color(0xFF17171F)
        )
    ) {
        Surface(Modifier.fillMaxSize(), color = Color(0xFF09090D)) {
            Column(Modifier.fillMaxSize().padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("ARO", color = Color(0xFFFF3158), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Black)
                    Spacer(Modifier.weight(1f))
                    if (token != null) TextButton(onClick = {
                        prefs.edit().clear().apply()
                        token = null; userId = null; videos = emptyList()
                        message = "Ты вышел из аккаунта"
                    }) { Text("Выйти") }
                }
                Text(message, color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(12.dp))

                if (token == null) {
                    Text(if (needsCode) "Подтверждение почты" else "Вход или регистрация", color = Color.White, style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(email, { email = it }, label = { Text("Email") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    if (!needsCode) {
                        OutlinedTextField(password, { password = it }, label = { Text("Пароль") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                        Spacer(Modifier.height(8.dp))
                        Button(
                            enabled = !busy && email.contains("@") && password.length >= 6,
                            onClick = {
                                scope.launch {
                                    busy = true
                                    try {
                                        api.signUp(email.trim(), password)
                                        needsCode = true
                                        message = "Код отправлен на почту. Введи 6 цифр."
                                    } catch (e: Exception) { message = e.message ?: "Ошибка регистрации" }
                                    finally { busy = false }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Создать аккаунт") }
                        OutlinedButton(
                            enabled = !busy && email.contains("@") && password.isNotEmpty(),
                            onClick = {
                                scope.launch {
                                    busy = true
                                    try {
                                        val result = api.signIn(email.trim(), password)
                                        token = result.getString("access_token")
                                        val user = result.getJSONObject("user")
                                        userId = user.getString("id")
                                        prefs.edit().putString("token", token).putString("user_id", userId).putString("email", email).apply()
                                        try { api.saveProfile(token!!, userId!!, email.trim()) } catch (_: Exception) {}
                                        message = "Вход выполнен"
                                    } catch (e: Exception) { message = e.message ?: "Ошибка входа" }
                                    finally { busy = false }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Войти") }
                    } else {
                        OutlinedTextField(code, { code = it.filter(Char::isDigit).take(6) }, label = { Text("Код из письма") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                        Button(
                            enabled = !busy && code.length == 6,
                            onClick = {
                                scope.launch {
                                    busy = true
                                    try {
                                        val result = JSONObject(api.verifyEmail(email.trim(), code))
                                        token = result.optString("access_token").takeIf { it.isNotBlank() }
                                        val user = result.optJSONObject("user")
                                        userId = user?.optString("id")
                                        if (token != null && userId != null) {
                                            prefs.edit().putString("token", token).putString("user_id", userId).putString("email", email).apply()
                                            try { api.saveProfile(token!!, userId!!, email.trim()) } catch (_: Exception) {}
                                            needsCode = false
                                            message = "Почта подтверждена. Аккаунт активен."
                                        } else {
                                            message = "Код принят. Теперь войди с паролем."
                                            needsCode = false
                                        }
                                    } catch (e: Exception) { message = e.message ?: "Неверный код" }
                                    finally { busy = false }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Подтвердить") }
                        TextButton(onClick = { needsCode = false }) { Text("Назад") }
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Лента", color = Color.White, style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = { refreshFeed() }) { Text("Обновить") }
                    }
                    OutlinedTextField(caption, { caption = it }, label = { Text("Подпись к видео") }, modifier = Modifier.fillMaxWidth())
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { picker.launch("video/*") }, modifier = Modifier.weight(1f)) { Text("Выбрать видео") }
                        Button(
                            enabled = !busy && pendingUri != null,
                            onClick = {
                                val uri = pendingUri
                                val t = token
                                val uid = userId
                                if (uri != null && t != null && uid != null) scope.launch {
                                    busy = true
                                    try {
                                        api.uploadVideo(uri, caption, t, uid)
                                        pendingUri = null; caption = ""
                                        message = "Видео опубликовано"
                                        videos = api.loadFeed(token)
                                    } catch (e: Exception) { message = e.message ?: "Ошибка загрузки" }
                                    finally { busy = false }
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("Опубликовать") }
                    }
                    Text("Максимум 5 МБ на файл. Автоматическое сжатие пока не включено.", color = Color(0xFFFFC56B), style = MaterialTheme.typography.bodySmall)
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.weight(1f)) {
                        items(videos, key = { it.id }) { video ->
                            Column(Modifier.fillMaxWidth().background(Color(0xFF17171F), RoundedCornerShape(14.dp)).padding(12.dp)) {
                                Text("@${video.username}", color = Color(0xFFFF5575), fontWeight = FontWeight.Bold)
                                if (video.caption.isNotBlank()) Text(video.caption, color = Color.White)
                                Spacer(Modifier.height(8.dp))
                                Button(onClick = {
                                    try {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(video.videoUrl)).setDataAndType(Uri.parse(video.videoUrl), "video/*"))
                                    } catch (_: Exception) { message = "Не удалось открыть видео" }
                                }, modifier = Modifier.fillMaxWidth()) { Text("Смотреть видео") }
                            }
                        }
                    }
                }
            }
        }
    }
}
