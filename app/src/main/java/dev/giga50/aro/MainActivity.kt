package dev.giga50.aro

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val AroPink = Color(0xFFFF2D83)
private val AroBlack = Color(0xFF050505)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { AroApp() }
    }
}

@Composable
private fun AroApp() {
    val context = LocalContext.current
    val api = remember { Supabase(context) }
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var otp by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var logged by remember { mutableStateOf(api.token != null) }
    var videos by remember { mutableStateOf(emptyList<Video>()) }
    var caption by remember { mutableStateOf("") }
    var tab by remember { mutableStateOf("Рекомендации") }
    var page by remember { mutableStateOf("Главная") }
    var commentTarget by remember { mutableStateOf<String?>(null) }
    var commentText by remember { mutableStateOf("") }

    fun refresh() {
        scope.launch {
            busy = true
            try {
                videos = withContext(Dispatchers.IO) { api.feed() }
                message = "Лента обновлена"
            } catch (t: Throwable) {
                message = t.message ?: "Ошибка загрузки ленты"
            } finally {
                busy = false
            }
        }
    }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                busy = true
                try {
                    val duration = withContext(Dispatchers.IO) {
                        readDuration(context, uri)
                    }
                    val compressedFile = VideoCompressor(context).compress(uri, duration)
                    val bytes = withContext(Dispatchers.IO) {
                        compressedFile.readBytes()
                    }
                    message = withContext(Dispatchers.IO) {
                        api.uploadVideo(bytes, caption)
                    }
                    caption = ""
                    videos = withContext(Dispatchers.IO) { api.feed() }
                } catch (t: Throwable) {
                    message = t.message ?: "Ошибка обработки видео"
                } finally {
                    busy = false
                }
            }
        }
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = AroPink,
            background = AroBlack,
            surface = Color(0xFF171717)
        )
    ) {
        if (!logged) {
            Column(
                Modifier.fillMaxSize().background(AroBlack).padding(24.dp),
                verticalArrangement = Arrangement.Center
            ) {
                Text("ARO", fontSize = 46.sp, fontWeight = FontWeight.Black, color = AroPink)
                Text("Короткие видео", color = Color.White)
                Spacer(Modifier.height(24.dp))
                OutlinedTextField(
                    email, { email = it },
                    label = { Text("Email") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    password, { password = it },
                    label = { Text("Пароль") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    otp, { otp = it },
                    label = { Text("Код из письма") },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        enabled = !busy,
                        onClick = {
                            runAuth(
                                scope,
                                { api.signup(email, password); "Код отправлен на почту" },
                                { message = it },
                                { busy = it }
                            )
                        }
                    ) {
                        Text("Регистрация")
                    }
                    Button(
                        enabled = !busy,
                        onClick = {
                            scope.launch {
                                busy = true
                                try {
                                    message = withContext(Dispatchers.IO) {
                                        api.verify(email, otp)
                                    }
                                    logged = true
                                    videos = withContext(Dispatchers.IO) { api.feed() }
                                } catch (t: Throwable) {
                                    message = t.message ?: "Ошибка подтверждения"
                                } finally {
                                    busy = false
                                }
                            }
                        }
                    ) {
                        Text("Подтвердить")
                    }
                }
                Button(
                    enabled = !busy,
                    onClick = {
                        scope.launch {
                            busy = true
                            try {
                                message = withContext(Dispatchers.IO) {
                                    api.login(email, password)
                                }
                                logged = true
                                videos = withContext(Dispatchers.IO) { api.feed() }
                            } catch (t: Throwable) {
                                message = t.message ?: "Ошибка входа"
                            } finally {
                                busy = false
                            }
                        }
                    }
                ) {
                    Text("Войти")
                }
                Status(message, busy)
            }
        } else {
            when (page) {
                "Я" -> ProfilePage(
                    videos.size,
                    onBack = { page = "Главная" },
                    onLogout = {
                        api.logout()
                        logged = false
                    }
                )
                "Входящие" -> StaticPage(
                    "Входящие",
                    "Уведомления и сообщения появятся здесь"
                ) { page = "Главная" }
                "Просмотр контента" -> StaticPage(
                    "Просмотр контента",
                    "Категории и подборки появятся здесь"
                ) { page = "Главная" }
                else -> FeedPage(
                    videos = videos,
                    selectedTab = tab,
                    onTab = { tab = it },
                    caption = caption,
                    onCaption = { caption = it },
                    busy = busy,
                    message = message,
                    onPick = { picker.launch("video/*") },
                    onRefresh = ::refresh,
                    onPage = { page = it },
                    onLike = { id ->
                        scope.launch {
                            try {
                                withContext(Dispatchers.IO) { api.toggleLike(id, true) }
                                refresh()
                            } catch (t: Throwable) {
                                message = t.message ?: "Ошибка лайка"
                            }
                        }
                    },
                    onComment = { commentTarget = it }
                )
            }
        }
    }

    commentTarget?.let { videoId ->
        var comments by remember(videoId) { mutableStateOf("Загрузка...") }
        LaunchedEffect(videoId) {
            try {
                comments = withContext(Dispatchers.IO) { api.comments(videoId) }
            } catch (t: Throwable) {
                comments = t.message ?: "Ошибка"
            }
        }
        AlertDialog(
            onDismissRequest = { commentTarget = null },
            title = { Text("Комментарии") },
            text = {
                Column {
                    Text(comments, maxLines = 7, overflow = TextOverflow.Ellipsis)
                    OutlinedTextField(
                        commentText,
                        { commentText = it },
                        label = { Text("Комментарий") }
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            try {
                                withContext(Dispatchers.IO) {
                                    api.addComment(videoId, commentText)
                                }
                                commentText = ""
                                comments = withContext(Dispatchers.IO) {
                                    api.comments(videoId)
                                }
                            } catch (t: Throwable) {
                                message = t.message ?: "Ошибка"
                            }
                        }
                    }
                ) {
                    Text("Отправить")
                }
            },
            dismissButton = {
                TextButton(onClick = { commentTarget = null }) {
                    Text("Закрыть")
                }
            }
        )
    }
}

private fun runAuth(
    scope: kotlinx.coroutines.CoroutineScope,
    task: suspend () -> String,
    setMessage: (String) -> Unit,
    setBusy: (Boolean) -> Unit
) {
    scope.launch {
        setBusy(true)
        try {
            setMessage(withContext(Dispatchers.IO) { task() })
        } catch (t: Throwable) {
            setMessage(t.message ?: "Ошибка")
        } finally {
            setBusy(false)
        }
    }
}

private fun readDuration(context: Context, uri: Uri): Long {
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(context, uri)
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            ?.toLongOrNull() ?: 8000L
    } finally {
        retriever.release()
    }
}

@Composable
private fun FeedPage(
    videos: List<Video>,
    selectedTab: String,
    onTab: (String) -> Unit,
    caption: String,
    onCaption: (String) -> Unit,
    busy: Boolean,
    message: String,
    onPick: () -> Unit,
    onRefresh: () -> Unit,
    onPage: (String) -> Unit,
    onLike: (String) -> Unit,
    onComment: (String) -> Unit
) {
    Box(Modifier.fillMaxSize().background(AroBlack)) {
        if (videos.isEmpty()) {
            Column(
                Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("В ARO пока нет видео", color = Color.White, fontSize = 20.sp)
                Text("Нажми + и опубликуй первое", color = Color.LightGray)
            }
        } else {
            val pager = rememberPagerState(pageCount = { videos.size })
            VerticalPager(state = pager, modifier = Modifier.fillMaxSize()) { index ->
                val video = videos[index]
                Box(Modifier.fillMaxSize()) {
                    VideoSurface(video.url, Modifier.fillMaxSize())
                    Column(
                        Modifier.align(Alignment.BottomStart)
                            .padding(start = 16.dp, bottom = 102.dp, end = 88.dp)
                    ) {
                        Text(
                            "@${video.username}",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        )
                        Text(
                            video.caption,
                            color = Color.White,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Column(
                        Modifier.align(Alignment.CenterEnd)
                            .padding(end = 12.dp, top = 120.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text("＋", color = Color.White, fontSize = 28.sp)
                        Text(
                            "♥",
                            color = AroPink,
                            fontSize = 36.sp,
                            modifier = Modifier.clickable { onLike(video.id) }
                        )
                        Text("${video.likes}", color = Color.White)
                        Text(
                            "▤",
                            color = Color.White,
                            fontSize = 30.sp,
                            modifier = Modifier.clickable { onComment(video.id) }
                        )
                        Text("35", color = Color.White, fontSize = 12.sp)
                        Text("▣", color = Color.White, fontSize = 28.sp)
                        Text("↗", color = Color.White, fontSize = 30.sp)
                    }
                }
            }
        }

        Row(
            Modifier.fillMaxWidth().align(Alignment.TopCenter)
                .padding(top = 12.dp, start = 8.dp, end = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf("Подписки", "Друзья", "Рекомендации").forEach { label ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable { onTab(label) }
                ) {
                    Text(
                        label,
                        color = if (selectedTab == label) Color.White else Color.LightGray,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    if (selectedTab == label) {
                        Box(
                            Modifier.padding(top = 5.dp).width(28.dp).height(3.dp)
                                .background(Color.White, CircleShape)
                        )
                    }
                }
            }
            Text("⌕", color = Color.White, fontSize = 32.sp)
        }

        TextButton(
            onClick = onRefresh,
            modifier = Modifier.align(Alignment.TopEnd).padding(top = 46.dp)
        ) {
            Text("Обновить", color = Color.White, fontSize = 10.sp)
        }

        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(Color(0xDD080808))
                .padding(horizontal = 8.dp, vertical = 5.dp)
        ) {
            if (caption.isNotBlank()) {
                OutlinedTextField(
                    caption,
                    onCaption,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Описание видео") },
                    singleLine = true
                )
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                NavItem("⌂", "Главная", onPage)
                NavItem("▦", "Просмотр контента", onPage)
                Box(
                    Modifier.size(54.dp, 38.dp)
                        .background(AroPink, RoundedCornerShape(10.dp))
                        .clickable(onClick = onPick),
                    contentAlignment = Alignment.Center
                ) {
                    Text("+", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                }
                NavItem("▢", "Входящие", onPage)
                NavItem("♙", "Я", onPage)
            }
            Status(message, busy)
        }
    }
}

@Composable
private fun NavItem(icon: String, label: String, onClick: (String) -> Unit) {
    Column(
        Modifier.width(68.dp).clickable { onClick(label) }.padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(icon, color = Color.White, fontSize = 24.sp)
        Text(label, color = Color.White, fontSize = 9.sp, maxLines = 1)
    }
}

@Composable
private fun ProfilePage(
    videoCount: Int,
    onBack: () -> Unit,
    onLogout: () -> Unit
) {
    Column(Modifier.fillMaxSize().background(Color.White).padding(18.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("♙＋", color = Color.Black, fontSize = 26.sp)
            Text(
                "⋮",
                color = Color.Black,
                fontSize = 26.sp,
                modifier = Modifier.clickable(onClick = onLogout)
            )
        }
        Spacer(Modifier.height(28.dp))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(112.dp).background(Color(0xFFEDEDED), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text("ARO", color = AroPink, fontSize = 30.sp, fontWeight = FontWeight.Black)
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            "giga50",
            color = Color.Black,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
        Text(
            "@giga50",
            color = Color.Gray,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
        Spacer(Modifier.height(22.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            Stat(videoCount.toString(), "Видео")
            Stat("0", "Подписчики")
            Stat("0", "Лайки")
        }
        Spacer(Modifier.height(18.dp))
        Text(
            "разработчик",
            color = Color.Black,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
        Spacer(Modifier.height(22.dp))
        Button(
            onClick = onBack,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        ) {
            Text("Назад")
        }
        Text("Видео", color = Color.Black, fontWeight = FontWeight.Bold)
        Text("Опубликовано: $videoCount", color = Color.Gray)
    }
}

@Composable
private fun Stat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = Color.Black, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(label, color = Color.Gray)
    }
}

@Composable
private fun StaticPage(title: String, subtitle: String, onBack: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Color.White).padding(24.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text(title, color = Color.Black, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Text(subtitle, color = Color.Gray)
        Button(onClick = onBack) { Text("Назад") }
    }
}

@Composable
private fun Status(message: String, busy: Boolean) {
    if (busy) {
        LinearProgressIndicator(Modifier.fillMaxWidth(), color = AroPink)
    }
    if (message.isNotBlank()) {
        Text(message, color = Color.White, fontSize = 11.sp, maxLines = 2)
    }
}

@Composable
private fun VideoSurface(url: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val exoPlayer = remember(url) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(url))
            repeatMode = ExoPlayer.REPEAT_MODE_ONE
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(exoPlayer) {
        onDispose { exoPlayer.release() }
    }
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            PlayerView(ctx).apply {
                useController = false
                player = exoPlayer
            }
        },
        update = { view ->
            view.player = exoPlayer
        }
    )
}
