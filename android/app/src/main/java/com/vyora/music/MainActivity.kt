package com.vyora.music

import android.content.ComponentName
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import com.google.common.util.concurrent.ListenableFuture

private val Background = Color(0xFF09090E)
private val SurfaceDark = Color(0xFF15141D)
private val Violet = Color(0xFF9B7CFF)
private val TextPrimary = Color(0xFFF6F3FF)
private val TextMuted = Color(0xFF9994A8)

private data class LocalTrack(val uri: Uri, val title: String)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { VYORAApp() } }
    }
}

@Composable
private fun VYORAApp() {
    val context = androidx.compose.ui.platform.LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var tracks by remember { mutableStateOf<List<LocalTrack>>(emptyList()) }
    var libraryLoaded by remember { mutableStateOf(false) }
    var controller by remember { mutableStateOf<MediaController?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var currentTitle by remember { mutableStateOf("Ничего не воспроизводится") }
    var currentPosition by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var currentIndex by remember { mutableIntStateOf(-1) }

    LaunchedEffect(context) {
        val restored = withContext(Dispatchers.IO) {
            runCatching {
                val prefs = context.getSharedPreferences("vyora_library", android.content.Context.MODE_PRIVATE)
                val raw = prefs.getString("tracks", "[]") ?: "[]"
                val json = JSONArray(raw)
                buildList {
                    for (index in 0 until json.length()) {
                        val item = json.optJSONObject(index) ?: continue
                        val uriText = item.optString("uri")
                        val title = item.optString("title")
                        if (uriText.isNotBlank()) {
                            val uri = Uri.parse(uriText)
                            val permission = context.contentResolver.persistedUriPermissions
                                .any { it.uri == uri && it.isReadPermission }
                            if (permission) add(LocalTrack(uri, title.ifBlank { queryDisplayName(context, uri) }))
                        }
                    }
                }
            }.getOrDefault(emptyList())
        }
        tracks = restored
        libraryLoaded = true
    }

    LaunchedEffect(tracks, libraryLoaded) {
        if (libraryLoaded) {
            withContext(Dispatchers.IO) {
                val json = JSONArray()
                tracks.forEach { track ->
                    json.put(JSONObject().put("uri", track.uri.toString()).put("title", track.title))
                }
                context.getSharedPreferences("vyora_library", android.content.Context.MODE_PRIVATE)
                    .edit().putString("tracks", json.toString()).apply()
            }
        }
    }

    DisposableEffect(context) {
        val token = SessionToken(context, ComponentName(context, com.vyora.music.playback.VYORAPlaybackService::class.java))
        val future: ListenableFuture<MediaController> =
            MediaController.Builder(context, token).buildAsync()
        future.addListener({
            runCatching { future.get() }.onSuccess { connected ->
                controller = connected
                isPlaying = connected.isPlaying
                currentTitle = connected.mediaMetadata.title?.toString() ?: "Ничего не воспроизводится"
                currentIndex = connected.currentMediaItemIndex
                duration = connected.duration.coerceAtLeast(0L)
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            controller?.release()
            controller = null
            if (!future.isDone) future.cancel(true)
        }
    }

    DisposableEffect(controller) {
        val player = controller ?: return@DisposableEffect onDispose { }
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) { isPlaying = playing }
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                currentTitle = mediaItem?.mediaMetadata?.title?.toString() ?: "Неизвестный трек"
                currentIndex = player.currentMediaItemIndex
                duration = player.duration.coerceAtLeast(0L)
            }
            override fun onPlaybackStateChanged(playbackState: Int) {
                duration = player.duration.coerceAtLeast(0L)
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    LaunchedEffect(controller, tracks) {
        val player = controller
        if (player != null && tracks.isNotEmpty() && player.currentMediaItem == null) {
            player.setMediaItems(tracks.map { track ->
                MediaItem.Builder().setUri(track.uri)
                    .setMediaMetadata(MediaMetadata.Builder().setTitle(track.title).build())
                    .build()
            })
            player.prepare()
        }
    }

    LaunchedEffect(controller, isPlaying) {
        while (controller != null && isPlaying) {
            currentPosition = controller?.currentPosition?.coerceAtLeast(0L) ?: 0L
            duration = controller?.duration?.coerceAtLeast(0L) ?: 0L
            delay(500)
        }
    }

    val importAudio = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        val imported = uris.map { uri ->
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            LocalTrack(uri, queryDisplayName(context, uri))
        }
        if (imported.isNotEmpty()) {
            val updatedTracks = (tracks + imported).distinctBy { it.uri }
            tracks = updatedTracks
            val items = updatedTracks.map { track ->
                MediaItem.Builder()
                    .setUri(track.uri)
                    .setMediaMetadata(MediaMetadata.Builder().setTitle(track.title).build())
                    .build()
            }
            controller?.setMediaItems(items)
            controller?.prepare()
            selectedTab = 3
        }
    }

    Surface(Modifier.fillMaxSize(), color = Background, contentColor = TextPrimary) {
        Column(Modifier.fillMaxSize().background(Background).padding(horizontal = 18.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("VYORA", color = TextPrimary, fontSize = 25.sp, fontWeight = FontWeight.Black, letterSpacing = 3.sp)
                    Text("MUSIC WITHOUT LIMITS", color = Violet, fontSize = 9.sp, letterSpacing = 2.sp)
                }
                IconButton(onClick = { selectedTab = 2 }) {
                    Icon(Icons.Default.Search, contentDescription = "Поиск", tint = TextPrimary)
                }
            }

            when (selectedTab) {
                3 -> {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text("Медиатека", fontSize = 25.sp, fontWeight = FontWeight.Bold)
                            Text("${tracks.size} локальных треков", color = TextMuted, fontSize = 12.sp)
                        }
                        FilledTonalButton(onClick = { importAudio.launch(arrayOf("audio/*")) }) {
                            Icon(Icons.Default.Add, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Импорт")
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    if (tracks.isEmpty()) {
                        EmptyLibrary { importAudio.launch(arrayOf("audio/*")) }
                    } else {
                        LazyColumn(contentPadding = PaddingValues(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            itemsIndexed(tracks, key = { _, track -> track.uri.toString() }) { index, track ->
                                Row(
                                    Modifier.fillMaxWidth()
                                        .background(SurfaceDark, RoundedCornerShape(16.dp))
                                        .clickable {
                                            controller?.let { player ->
                                                player.setMediaItems(tracks.map { item ->
                                                    MediaItem.Builder().setUri(item.uri)
                                                        .setMediaMetadata(MediaMetadata.Builder().setTitle(item.title).build())
                                                        .build()
                                                }, index, 0L)
                                                player.prepare()
                                                player.play()
                                            }
                                        }.padding(13.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(Modifier.size(44.dp).background(Color(0xFF29213D), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.LibraryMusic, contentDescription = null, tint = Violet)
                                    }
                                    Text(track.title, Modifier.weight(1f).padding(horizontal = 12.dp), color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp)
                                    Icon(Icons.Default.PlayArrow, contentDescription = "Воспроизвести", tint = Violet)
                                }
                            }
                        }
                    }
                }
                2 -> {
                    Text("Поиск", fontSize = 25.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(10.dp))
                    Text("Онлайн-каталог подключим следующим этапом. Сейчас можно импортировать аудио с устройства.", color = TextMuted, fontSize = 14.sp)
                    Spacer(Modifier.height(18.dp))
                    FilledTonalButton(onClick = { importAudio.launch(arrayOf("audio/*")) }) { Text("Добавить музыку с устройства") }
                }
                else -> {
                    Column(
                        Modifier.fillMaxWidth()
                            .background(Brush.linearGradient(listOf(Color(0xFF30234F), Color(0xFF171522), Color(0xFF111119))), RoundedCornerShape(26.dp))
                            .padding(22.dp)
                    ) {
                        Text("ТВОЯ МУЗЫКА — ТВОЁ ПРОСТРАНСТВО", color = Color(0xFFC9B9FF), fontSize = 10.sp, letterSpacing = 1.2.sp)
                        Spacer(Modifier.height(12.dp))
                        Text("Слушай своё.\nОткрывай новое.", color = TextPrimary, fontSize = 29.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(10.dp))
                        Text("Добавь аудиофайлы с устройства и собери личную коллекцию.", color = Color(0xFFC5BED4), fontSize = 13.sp)
                        Spacer(Modifier.height(18.dp))
                        FilledTonalButton(onClick = { importAudio.launch(arrayOf("audio/*")) }) {
                            Icon(Icons.Default.Add, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Импортировать музыку")
                        }
                    }
                    Spacer(Modifier.height(25.dp))
                    Text("ТВОЯ БИБЛИОТЕКА", color = TextMuted, fontSize = 11.sp, letterSpacing = 1.4.sp)
                    Spacer(Modifier.height(10.dp))
                    listOf("Недавно прослушанное", "Любимые треки", "Мои плейлисты").forEachIndexed { index, label ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(42.dp).background(SurfaceDark, RoundedCornerShape(13.dp)), contentAlignment = Alignment.Center) {
                                Icon(if (index == 1) Icons.Default.FavoriteBorder else Icons.Default.LibraryMusic, contentDescription = null, tint = Violet)
                            }
                            Text(label, Modifier.padding(start = 13.dp), color = TextPrimary, fontSize = 14.sp)
                        }
                    }
                    if (tracks.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        Text("Добавлено треков: ${tracks.size}", color = TextMuted, fontSize = 12.sp)
                    }
                }
            }

            Spacer(Modifier.weight(1f, fill = false))
            if (controller != null && (currentIndex >= 0 || isPlaying)) {
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp)
                        .background(Color(0xFF211B30), RoundedCornerShape(17.dp)).padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(currentTitle, color = TextPrimary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (isPlaying) "Сейчас играет" else "На паузе", color = TextMuted, fontSize = 10.sp)
                    }
                    IconButton(onClick = { if (isPlaying) controller?.pause() else controller?.play() }) {
                        Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = if (isPlaying) "Пауза" else "Играть", tint = Violet)
                    }
                    IconButton(onClick = { controller?.seekToNextMediaItem() }) {
                        Icon(Icons.Default.SkipNext, contentDescription = "Следующий трек", tint = TextPrimary)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth().background(SurfaceDark, RoundedCornerShape(21.dp)).padding(vertical = 11.dp, horizontal = 5.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val tabs = listOf("Главная" to Icons.Default.Home, "Обзор" to Icons.Default.Explore, "Поиск" to Icons.Default.Search, "Медиатека" to Icons.Default.LibraryMusic)
                tabs.forEachIndexed { index, tab ->
                    Column(Modifier.clickable { selectedTab = index }.padding(horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(tab.second, contentDescription = tab.first, tint = if (selectedTab == index) Violet else TextMuted)
                        Text(tab.first, color = if (selectedTab == index) Violet else TextMuted, fontSize = 9.sp)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun EmptyLibrary(onImport: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(top = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Default.LibraryMusic, contentDescription = null, tint = Violet, modifier = Modifier.size(48.dp))
        Spacer(Modifier.height(14.dp))
        Text("Здесь пока пусто", color = TextPrimary, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Text("Импортируй аудиофайлы с устройства.", color = TextMuted, fontSize = 12.sp)
        Spacer(Modifier.height(16.dp))
        Button(onClick = onImport) { Text("Выбрать аудио") }
    }
}

private fun queryDisplayName(context: android.content.Context, uri: Uri): String {
    var name: String? = null
    val cursor: Cursor? = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
    cursor?.use {
        if (it.moveToFirst()) {
            val index = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (index >= 0) name = it.getString(index)
        }
    }
    return name ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Неизвестный трек"
}
