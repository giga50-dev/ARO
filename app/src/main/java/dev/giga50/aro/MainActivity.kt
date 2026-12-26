package dev.giga50.aro

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream

class MainActivity:ComponentActivity() {
    override fun onCreate(savedInstanceState:Bundle?) { super.onCreate(savedInstanceState); setContent { AroApp() } }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AroApp() {
    val context= LocalContext.current
    val api= remember { Supabase(context) }
    val scope= rememberCoroutineScope()
    var email by remember { mutableStateOf("") }; var password by remember { mutableStateOf("") }; var otp by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }
    var logged by remember { mutableStateOf(api.token!=null) }; var videos by remember { mutableStateOf(emptyList<Video>()) }
    var caption by remember { mutableStateOf("") }; var showComments by remember { mutableStateOf(false) }; var comment by remember { mutableStateOf("") }
    var currentVideo by remember { mutableStateOf<Video?>(null) }; var commentsText by remember { mutableStateOf("") }
    val picker= rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if(uri!=null) scope.launch {
            busy=true
            try {
                val duration=8000L // Conservative estimate for the 5 MB target.
                val compressed=withContext(Dispatchers.IO) { VideoCompressor(context).compress(uri,duration) }
                val bytes=withContext(Dispatchers.IO) { compressed.readBytes() }
                message=withContext(Dispatchers.IO) { api.uploadVideo(bytes,caption) }
                videos=withContext(Dispatchers.IO){api.feed()}
            } catch(t:Throwable){message=t.message ?: "Ошибка загрузки"} finally {busy=false}
        }
    }
    fun run(block:suspend()->String) { scope.launch { busy=true; try { message=withContext(Dispatchers.IO){block()} } catch(t:Throwable){message=t.message ?: "Ошибка"} finally {busy=false} } }
    MaterialTheme(colorScheme=darkColorScheme(primary=Color(0xFFFF3158),background=Color.Black,surface=Color(0xFF171717))) {
        if(!logged) {
            Column(Modifier.fillMaxSize().background(Color.Black).padding(24.dp),verticalArrangement=Arrangement.Center) {
                Text("ARO",fontSize=42.sp,fontWeight=FontWeight.Black,color=Color(0xFFFF3158))
                Text("Короткие видео",color=Color.White)
                Spacer(Modifier.height(24.dp))
                OutlinedTextField(email,{email=it},label={Text("Email")},modifier=Modifier.fillMaxWidth())
                OutlinedTextField(password,{password=it},label={Text("Пароль")},modifier=Modifier.fillMaxWidth())
                OutlinedTextField(otp,{otp=it},label={Text("Код из письма")},modifier=Modifier.fillMaxWidth())
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    Button(enabled=!busy,onClick={run{api.signup(email,password); "Код отправлен на почту"}}){Text("Регистрация")}
                    Button(enabled=!busy,onClick={run{api.verify(email,otp); logged=true; "Аккаунт подтверждён"}}){Text("Подтвердить")}
                }
                Button(enabled=!busy,onClick={run{api.login(email,password); logged=true; "Вход выполнен"}}){Text("Войти")}
                Status(message,busy)
            }
        } else {
            LaunchedEffect(logged) { run { videos=api.feed(); "Лента обновлена" } }
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                if(videos.isEmpty()) Column(Modifier.align(Alignment.Center),horizontalAlignment=Alignment.CenterHorizontally) {
                    Text("В ARO пока нет видео",color=Color.White,fontSize=20.sp)
                    Text("Нажми + и опубликуй первое",color=Color.LightGray)
                } else {
                    val pager= rememberPagerState(pageCount={videos.size})
                    VerticalPager(state=pager,modifier=Modifier.fillMaxSize()) { page ->
                        val v=videos[page]
                        Box(Modifier.fillMaxSize()) {
                            VideoSurface(v.url,Modifier.fillMaxSize())
                            Column(Modifier.align(Alignment.BottomStart).padding(start=16.dp,bottom=34.dp,end=88.dp)) {
                                Text("@${v.username}",color=Color.White,fontWeight=FontWeight.Bold,fontSize=18.sp)
                                Text(v.caption,color=Color.White)
                            }
                            Column(Modifier.align(Alignment.BottomEnd).padding(end=14.dp,bottom=40.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(18.dp)) {
                                Text("♥",color=Color(0xFFFF3158),fontSize=34.sp)
                                Text("${v.likes}",color=Color.White)
                                Text("💬",color=Color.White,fontSize=28.sp)
                                Text("Комментарии",color=Color.White,fontSize=10.sp)
                                Text("↗",color=Color.White,fontSize=28.sp)
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().align(Alignment.TopCenter).padding(16.dp),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
                    Text("ARO",fontSize=28.sp,fontWeight=FontWeight.Black,color=Color(0xFFFF3158))
                    Text("Для тебя",color=Color.White,fontWeight=FontWeight.Bold)
                    TextButton(onClick={api.logout();logged=false}){Text("Выйти",color=Color.White)}
                }
                Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color(0x99000000)).padding(8.dp)) {
                    OutlinedTextField(caption,{caption=it},modifier=Modifier.fillMaxWidth(),placeholder={Text("Описание видео")})
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically) {
                        Button(enabled=!busy,onClick={picker.launch("video/*")}){Text("+ Опубликовать")}
                        Button(onClick={run{videos=api.feed();"Лента обновлена"}}){Text("Обновить")}
                    }
                    Status(message,busy)
                }
            }
        }
    }
}

@Composable
private fun Status(message:String,busy:Boolean) {
    if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    if(message.isNotBlank()) Text(message,color=Color.White,fontSize=12.sp)
}

@Composable
private fun VideoSurface(url:String,modifier:Modifier=Modifier) {
    val context= LocalContext.current
    val player= remember(url) { ExoPlayer.Builder(context).build().apply { setMediaItem(MediaItem.fromUri(url)); repeatMode=ExoPlayer.REPEAT_MODE_ONE; prepare(); playWhenReady=true } }
    DisposableEffect(player) { onDispose { player.release() } }
    AndroidView(modifier=modifier, factory={ctx -> PlayerView(ctx).apply { useController=false; this.player=player }}, update={it.player=player})
}
