package dev.giga50.aro

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView

private val AroBlack = Color(0xFF090909)
private val AroPink = Color(0xFFFF315B)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { AroApp() }
    }
}

@Composable
private fun AroApp() {
    var selectedVideo by remember { mutableStateOf<Uri?>(null) }
    var selectedTab by remember { mutableStateOf("Главная") }
    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri -> selectedVideo = uri }

    MaterialTheme(
        colorScheme = darkColorScheme(
            background = AroBlack,
            surface = Color(0xFF171717),
            primary = AroPink
        )
    ) {
        Scaffold(
            containerColor = AroBlack,
            bottomBar = {
                NavigationBar(containerColor = Color(0xFF111111)) {
                    NavigationBarItem(
                        selected = selectedTab == "Главная",
                        onClick = { selectedTab = "Главная" },
                        icon = { Icon(Icons.Default.Home, null) },
                        label = { Text("Главная") }
                    )
                    NavigationBarItem(
                        selected = selectedTab == "Поиск",
                        onClick = { selectedTab = "Поиск" },
                        icon = { Icon(Icons.Default.Search, null) },
                        label = { Text("Поиск") }
                    )
                    NavigationBarItem(
                        selected = false,
                        onClick = { picker.launch("video/*") },
                        icon = {
                            Icon(
                                Icons.Default.Add,
                                null,
                                modifier = Modifier
                                    .background(AroPink, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 10.dp, vertical = 3.dp),
                                tint = Color.White
                            )
                        },
                        label = { Text("Загрузить") }
                    )
                    NavigationBarItem(
                        selected = selectedTab == "Лайки",
                        onClick = { selectedTab = "Лайки" },
                        icon = { Icon(Icons.Default.Favorite, null) },
                        label = { Text("Лайки") }
                    )
                    NavigationBarItem(
                        selected = selectedTab == "Профиль",
                        onClick = { selectedTab = "Профиль" },
                        icon = { Icon(Icons.Default.Person, null) },
                        label = { Text("Профиль") }
                    )
                }
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("ARO", color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.Black)
                    Text("Для тебя", color = AroPink, fontWeight = FontWeight.Bold)
                }

                when (selectedTab) {
                    "Главная" -> {
                        if (selectedVideo != null) {
                            VideoPreview(uri = selectedVideo!!)
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color(0xFF101010)),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("ARO", color = AroPink, fontSize = 54.sp, fontWeight = FontWeight.Black)
                                    Spacer(Modifier.height(8.dp))
                                    Text("Твоя лента коротких видео", color = Color.White, fontSize = 18.sp)
                                    Spacer(Modifier.height(8.dp))
                                    Text("Нажми «Загрузить», чтобы выбрать видео", color = Color.LightGray)
                                }
                            }
                        }
                    }
                    "Поиск" -> EmptyPage("Поиск видео появится здесь")
                    "Лайки" -> EmptyPage("Понравившиеся видео появятся здесь")
                    else -> EmptyPage("Профиль пользователя")
                }
            }
        }
    }
}

@Composable
private fun VideoPreview(uri: Uri) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val player = remember(uri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(uri))
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(player) {
        onDispose { player.release() }
    }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    this.player = player
                    useController = true
                }
            },
            modifier = Modifier.fillMaxSize()
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(18.dp)
        ) {
            Text("@твой_профиль", color = Color.White, fontWeight = FontWeight.Bold)
            Text("Предпросмотр выбранного видео", color = Color.White)
        }
    }
}

@Composable
private fun EmptyPage(message: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(message, color = Color.LightGray)
    }
}
