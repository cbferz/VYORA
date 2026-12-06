package com.vyora.music

import com.vyora.music.ui.VYORAGlassRoot
import com.vyora.music.catalog.CatalogTrack
import com.vyora.music.catalog.JamendoCatalog
import coil.compose.AsyncImage
import com.vyora.music.ui.VYORAGlassPanel

import android.content.ComponentName
import android.database.Cursor
import android.graphics.BitmapFactory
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
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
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
import androidx.room.Room
import com.vyora.music.data.AudioMetadataExtractor
import com.vyora.music.data.FavoriteEntity
import com.vyora.music.data.ListeningHistoryEntity
import com.vyora.music.data.PlaylistEntity
import com.vyora.music.data.PlaylistTrackEntity
import com.vyora.music.data.TrackEntity
import com.vyora.music.data.VYORADatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.flowOf
import org.json.JSONArray
import org.json.JSONObject
import com.google.common.util.concurrent.ListenableFuture

private val Background = Color(0xFF09090E)
private val SurfaceDark = Color(0xFF15141D)
private val Violet = Color(0xFF9B7CFF)
private val TextPrimary = Color(0xFFF6F3FF)
private val TextMuted = Color(0xFF9994A8)

private data class LocalTrack(
    val uri: Uri,
    val title: String,
    val artist: String = "",
    val album: String = "",
    val durationMs: Long = 0L,
    val artworkPath: String? = null
)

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
    val database = remember(context) {
        Room.databaseBuilder(context.applicationContext, VYORADatabase::class.java, "vyora-library.db")
            .addMigrations(VYORADatabase.MIGRATION_1_2)
            .build()
    }
    val dao = remember(database) { database.dao() }
    val trackEntities by dao.observeTracks().collectAsState(initial = emptyList())
    val favoriteEntities by dao.observeFavorites().collectAsState(initial = emptyList())
    val favoriteUris = remember(favoriteEntities) { favoriteEntities.map { it.trackUri }.toSet() }
    val historyEntries by dao.observeHistory().collectAsState(initial = emptyList())
    val playlists by dao.observePlaylists().collectAsState(initial = emptyList())
    var selectedPlaylistId by remember { mutableStateOf<Long?>(null) }
    val selectedPlaylistTracks by remember(selectedPlaylistId) {
        selectedPlaylistId?.let { dao.observePlaylistTracks(it) } ?: flowOf(emptyList())
    }.collectAsState(initial = emptyList())
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var playlistName by remember { mutableStateOf("") }
    var addTrackUri by remember { mutableStateOf<String?>(null) }
    val tracks = remember(trackEntities) {
        trackEntities.map { LocalTrack(Uri.parse(it.uri), it.title, it.artist, it.album, it.durationMs, it.artworkPath) }
    }
    val scope = rememberCoroutineScope()
    val catalogPrefs = remember(context) {
        context.getSharedPreferences("vyora_catalog", android.content.Context.MODE_PRIVATE)
    }
    var jamendoClientId by remember { mutableStateOf(catalogPrefs.getString("client_id", JamendoCatalog.TEST_CLIENT_ID) ?: JamendoCatalog.TEST_CLIENT_ID) }
    var catalogQuery by remember { mutableStateOf("") }
    var catalogTracks by remember { mutableStateOf<List<CatalogTrack>>(emptyList()) }
    var catalogLoading by remember { mutableStateOf(false) }
    var catalogError by remember { mutableStateOf<String?>(null) }
    var catalogSearched by remember { mutableStateOf(false) }

    fun searchCatalog(query: String = catalogQuery) {
        if (query.isBlank()) {
            catalogError = "Введи название трека или исполнителя."
            return
        }
        catalogLoading = true
        catalogError = null
        catalogSearched = true
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    JamendoCatalog.search(query, jamendoClientId)
                }
            }.onSuccess { results ->
                catalogTracks = results
                if (results.isEmpty()) catalogError = "Ничего не найдено. Попробуй другой запрос."
            }.onFailure { error ->
                catalogTracks = emptyList()
                catalogError = error.message ?: "Не удалось загрузить каталог."
            }
            catalogLoading = false
        }
    }

    LaunchedEffect(trackEntities) {
        val needsMetadata = trackEntities.filter {
            it.artist.isBlank() && it.album.isBlank() && it.durationMs == 0L && it.artworkPath == null
        }
        needsMetadata.forEach { track ->
            val metadata = AudioMetadataExtractor.extract(context, Uri.parse(track.uri), track.title)
            dao.updateTrackMetadata(track.uri, metadata.title, metadata.artist, metadata.album, metadata.durationMs, metadata.artworkPath)
        }
    }
    var controller by remember { mutableStateOf<MediaController?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var currentTitle by remember { mutableStateOf("Ничего не воспроизводится") }
    var currentPosition by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var currentIndex by remember { mutableIntStateOf(-1) }
    var shuffleEnabled by remember { mutableStateOf(false) }
    var repeatMode by remember { mutableIntStateOf(Player.REPEAT_MODE_OFF) }
    var queueVersion by remember { mutableIntStateOf(0) }

    LaunchedEffect(database) {
        withContext(Dispatchers.IO) {
            val prefs = context.getSharedPreferences("vyora_library", android.content.Context.MODE_PRIVATE)
            if (!prefs.getBoolean("room_migration_v1", false)) {
                val legacy = runCatching { JSONArray(prefs.getString("tracks", "[]") ?: "[]") }.getOrNull()
                val imported = buildList {
                    if (legacy != null) {
                        for (index in 0 until legacy.length()) {
                            val item = legacy.optJSONObject(index) ?: continue
                            val uriText = item.optString("uri")
                            if (uriText.isBlank()) continue
                            val uri = Uri.parse(uriText)
                            val hasPermission = context.contentResolver.persistedUriPermissions
                                .any { it.uri == uri && it.isReadPermission }
                            if (hasPermission) add(
                                TrackEntity(
                                    uri = uriText,
                                    title = item.optString("title").ifBlank { queryDisplayName(context, uri) }
                                )
                            )
                        }
                    }
                }
                if (imported.isNotEmpty()) dao.upsertTracks(imported)
                prefs.edit().putBoolean("room_migration_v1", true).apply()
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
            override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) { queueVersion++ }
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                queueVersion++
                mediaItem?.mediaId?.takeIf { it.isNotBlank() }?.let { uri ->
                    scope.launch { dao.addHistoryEntry(ListeningHistoryEntity(trackUri = uri)) }
                }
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
                MediaItem.Builder().setUri(track.uri).setMediaId(track.uri.toString())
                    .setMediaMetadata(MediaMetadata.Builder().setTitle(track.title).setArtist(track.artist).setAlbumTitle(track.album).build())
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
            scope.launch {
                val enriched = imported.map { track ->
                    val metadata = AudioMetadataExtractor.extract(context, track.uri, track.title)
                    TrackEntity(
                        uri = track.uri.toString(),
                        title = metadata.title,
                        artist = metadata.artist,
                        album = metadata.album,
                        durationMs = metadata.durationMs,
                        artworkPath = metadata.artworkPath
                    )
                }
                withContext(Dispatchers.IO) { dao.upsertTracks(enriched) }
                val importedTracks = enriched.map { entity ->
                    LocalTrack(Uri.parse(entity.uri), entity.title, entity.artist, entity.album, entity.durationMs, entity.artworkPath)
                }
                val updatedTracks = (tracks + importedTracks).distinctBy { it.uri }
                val items = updatedTracks.map { track ->
                    MediaItem.Builder()
                        .setUri(track.uri)
                        .setMediaId(track.uri.toString())
                        .setMediaMetadata(
                            MediaMetadata.Builder()
                                .setTitle(track.title)
                                .setArtist(track.artist)
                                .setAlbumTitle(track.album)
                                .build()
                        )
                        .build()
                }
                controller?.setMediaItems(items)
                controller?.prepare()
            }
            selectedTab = 3
        }
    }

    VYORAGlassRoot {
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
                6 -> {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { selectedTab = 0 }) { Icon(Icons.Default.SkipPrevious, contentDescription = "Назад", tint = TextPrimary) }
                        Column(Modifier.weight(1f)) {
                            Text("Избранное", fontSize = 25.sp, fontWeight = FontWeight.Bold)
                            Text("${favoriteUris.size} треков", color = TextMuted, fontSize = 12.sp)
                        }
                    }
                    val favoriteTracks = tracks.filter { it.uri.toString() in favoriteUris }
                    if (favoriteTracks.isEmpty()) EmptyLibrary { selectedTab = 3 }
                    else LazyColumn(contentPadding = PaddingValues(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        itemsIndexed(favoriteTracks, key = { _, track -> track.uri.toString() }) { _, track ->
                            Row(Modifier.fillMaxWidth().background(SurfaceDark, RoundedCornerShape(16.dp)).clickable {
                                controller?.let { player ->
                                    player.setMediaItems(favoriteTracks.map { item -> MediaItem.Builder().setUri(item.uri).setMediaId(item.uri.toString()).setMediaMetadata(MediaMetadata.Builder().setTitle(item.title).setArtist(item.artist).setAlbumTitle(item.album).build()).build() })
                                    player.prepare(); player.play(); selectedTab = 4
                                }
                            }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Favorite, contentDescription = null, tint = Violet)
                                Text(track.title, Modifier.weight(1f).padding(horizontal = 12.dp), color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                IconButton(onClick = { scope.launch { dao.removeFavorite(track.uri.toString()) } }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Убрать из избранного", tint = TextMuted)
                                }
                            }
                        }
                    }
                }
                7 -> {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { selectedTab = 0 }) { Icon(Icons.Default.SkipPrevious, contentDescription = "Назад", tint = TextPrimary) }
                        Column {
                            Text("История", fontSize = 25.sp, fontWeight = FontWeight.Bold)
                            Text("Последние 100 запусков", color = TextMuted, fontSize = 12.sp)
                        }
                    }
                    if (historyEntries.isEmpty()) EmptyLibrary { selectedTab = 3 }
                    else LazyColumn(contentPadding = PaddingValues(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        itemsIndexed(historyEntries, key = { _, entry -> entry.id }) { _, entry ->
                            val track = tracks.firstOrNull { it.uri.toString() == entry.trackUri }
                            if (track != null) {
                                Row(Modifier.fillMaxWidth().background(SurfaceDark, RoundedCornerShape(16.dp)).clickable {
                                    controller?.let { player ->
                                        player.setMediaItem(MediaItem.Builder().setUri(track.uri).setMediaId(entry.trackUri).setMediaMetadata(MediaMetadata.Builder().setTitle(track.title).build()).build())
                                        player.prepare(); player.play(); selectedTab = 4
                                    }
                                }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.History, contentDescription = null, tint = Violet)
                                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                        Text(track.title, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(java.text.SimpleDateFormat("dd.MM.yyyy · HH:mm", java.util.Locale.getDefault()).format(java.util.Date(entry.playedAt)), color = TextMuted, fontSize = 10.sp)
                                    }
                                }
                            }
                        }
                    }
                }
                8 -> {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { selectedTab = 0 }) { Icon(Icons.Default.SkipPrevious, contentDescription = "Назад", tint = TextPrimary) }
                        Column(Modifier.weight(1f)) {
                            Text("Плейлисты", fontSize = 25.sp, fontWeight = FontWeight.Bold)
                            Text("${playlists.size} коллекций", color = TextMuted, fontSize = 12.sp)
                        }
                        FilledTonalButton(onClick = { playlistName = ""; showCreatePlaylist = true }) { Icon(Icons.Default.Add, contentDescription = null); Text("Создать") }
                    }
                    if (playlists.isEmpty()) EmptyLibrary { showCreatePlaylist = true }
                    else LazyColumn(contentPadding = PaddingValues(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        itemsIndexed(playlists, key = { _, playlist -> playlist.id }) { _, playlist ->
                            Row(Modifier.fillMaxWidth().background(SurfaceDark, RoundedCornerShape(16.dp)).clickable {
                                selectedPlaylistId = playlist.id; selectedTab = 9
                            }.padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.QueueMusic, contentDescription = null, tint = Violet)
                                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                    Text(playlist.name, color = TextPrimary, fontWeight = FontWeight.SemiBold)
                                    Text("Открыть плейлист", color = TextMuted, fontSize = 11.sp)
                                }
                                Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Violet)
                            }
                        }
                    }
                }
                9 -> {
                    val playlist = playlists.firstOrNull { it.id == selectedPlaylistId }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { selectedTab = 8 }) { Icon(Icons.Default.SkipPrevious, contentDescription = "Назад", tint = TextPrimary) }
                        Column {
                            Text(playlist?.name ?: "Плейлист", fontSize = 23.sp, fontWeight = FontWeight.Bold)
                            Text("${selectedPlaylistTracks.size} треков", color = TextMuted, fontSize = 12.sp)
                        }
                    }
                    if (selectedPlaylistTracks.isEmpty()) EmptyLibrary { selectedTab = 3 }
                    else LazyColumn(contentPadding = PaddingValues(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        itemsIndexed(selectedPlaylistTracks, key = { _, track -> track.uri }) { _, track ->
                            Row(Modifier.fillMaxWidth().background(SurfaceDark, RoundedCornerShape(16.dp)).clickable {
                                controller?.let { player ->
                                    player.setMediaItem(MediaItem.Builder().setUri(Uri.parse(track.uri)).setMediaId(track.uri).setMediaMetadata(MediaMetadata.Builder().setTitle(track.title).build()).build())
                                    player.prepare(); player.play(); selectedTab = 4
                                }
                            }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.LibraryMusic, contentDescription = null, tint = Violet)
                                Text(track.title, Modifier.weight(1f).padding(horizontal = 12.dp), color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                IconButton(onClick = { scope.launch { selectedPlaylistId?.let { dao.removeTrackFromPlaylist(it, track.uri) } } }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Удалить из плейлиста", tint = TextMuted)
                                }
                            }
                        }
                    }
                }
                4 -> {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { selectedTab = 0 }) { Icon(Icons.Default.Explore, contentDescription = "Назад", tint = TextPrimary) }
                            Spacer(Modifier.weight(1f))
                            Text("СЕЙЧАС ИГРАЕТ", color = TextMuted, fontSize = 10.sp, letterSpacing = 2.sp)
                            Spacer(Modifier.weight(1f))
                            IconButton(onClick = { selectedTab = 5 }) { Icon(Icons.Default.QueueMusic, contentDescription = "Очередь", tint = TextPrimary) }
                        }
                        Spacer(Modifier.height(26.dp))
                        Box(Modifier.fillMaxWidth().aspectRatio(1f).background(Brush.linearGradient(listOf(Color(0xFF49366E), Color(0xFF171522), Color(0xFF0D0C13))), RoundedCornerShape(28.dp)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.LibraryMusic, contentDescription = null, tint = Color(0xFFBDA8FF), modifier = Modifier.size(100.dp))
                        }
                        Spacer(Modifier.height(28.dp))
                        Text(currentTitle, color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Локальная медиатека", color = TextMuted, fontSize = 13.sp)
                        Spacer(Modifier.height(24.dp))
                        Slider(
                            value = if (duration > 0L) currentPosition.coerceIn(0L, duration).toFloat() else 0f,
                            onValueChange = { currentPosition = it.toLong() },
                            onValueChangeFinished = { controller?.seekTo(currentPosition) },
                            valueRange = 0f..duration.coerceAtLeast(1L).toFloat(),
                            enabled = duration > 0L,
                            colors = SliderDefaults.colors(thumbColor = Violet, activeTrackColor = Violet)
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(formatTime(currentPosition), color = TextMuted, fontSize = 11.sp)
                            Text(formatTime(duration), color = TextMuted, fontSize = 11.sp)
                        }
                        Spacer(Modifier.height(18.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { shuffleEnabled = !shuffleEnabled; controller?.shuffleModeEnabled = shuffleEnabled }) {
                                Icon(Icons.Default.Shuffle, contentDescription = "Перемешать", tint = if (shuffleEnabled) Violet else TextMuted)
                            }
                            IconButton(onClick = { controller?.seekToPreviousMediaItem() }, modifier = Modifier.size(54.dp)) {
                                Icon(Icons.Default.SkipPrevious, contentDescription = "Предыдущий трек", tint = TextPrimary, modifier = Modifier.size(34.dp))
                            }
                            FilledIconButton(onClick = { if (isPlaying) controller?.pause() else controller?.play() }, modifier = Modifier.size(68.dp), colors = IconButtonDefaults.filledIconButtonColors(containerColor = Violet)) {
                                Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = if (isPlaying) "Пауза" else "Играть", tint = Color.White, modifier = Modifier.size(36.dp))
                            }
                            IconButton(onClick = { controller?.seekToNextMediaItem() }, modifier = Modifier.size(54.dp)) {
                                Icon(Icons.Default.SkipNext, contentDescription = "Следующий трек", tint = TextPrimary, modifier = Modifier.size(34.dp))
                            }
                            IconButton(onClick = {
                                repeatMode = when (repeatMode) { Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL; Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE; else -> Player.REPEAT_MODE_OFF }
                                controller?.repeatMode = repeatMode
                            }) {
                                Icon(Icons.Default.Repeat, contentDescription = "Повтор", tint = if (repeatMode == Player.REPEAT_MODE_OFF) TextMuted else Violet)
                            }
                        }
                        Text(when (repeatMode) { Player.REPEAT_MODE_ONE -> "Повтор трека"; Player.REPEAT_MODE_ALL -> "Повтор очереди"; else -> "Повтор выключен" }, color = TextMuted, fontSize = 10.sp)
                    }
                }
                5 -> {
                    val player = controller
                    val queueItems = remember(player, queueVersion) {
                        if (player == null) emptyList() else
                            (0 until player.mediaItemCount).map { index -> player.getMediaItemAt(index) }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { selectedTab = 4 }) {
                            Icon(Icons.Default.SkipPrevious, contentDescription = "Назад", tint = TextPrimary)
                        }
                        Column(Modifier.weight(1f)) {
                            Text("Очередь", fontSize = 25.sp, fontWeight = FontWeight.Bold)
                            Text("${queueItems.size} треков", color = TextMuted, fontSize = 12.sp)
                        }
                        TextButton(onClick = {
                            player?.clearMediaItems()
                            queueVersion++
                        }, enabled = queueItems.isNotEmpty()) { Text("Очистить", color = Violet) }
                    }
                    Spacer(Modifier.height(16.dp))
                    if (queueItems.isEmpty()) {
                        Column(Modifier.fillMaxWidth().padding(top = 56.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.QueueMusic, contentDescription = null, tint = Violet, modifier = Modifier.size(48.dp))
                            Spacer(Modifier.height(14.dp))
                            Text("Очередь пуста", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(6.dp))
                            Text("Добавь музыку из медиатеки.", color = TextMuted, fontSize = 12.sp)
                            Spacer(Modifier.height(16.dp))
                            Button(onClick = { selectedTab = 3 }) { Text("Открыть медиатеку") }
                        }
                    } else {
                        LazyColumn(contentPadding = PaddingValues(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            itemsIndexed(queueItems) { index, item ->
                                val isCurrent = index == (player?.currentMediaItemIndex ?: -1)
                                Row(
                                    Modifier.fillMaxWidth()
                                        .background(if (isCurrent) Color(0xFF29213D) else SurfaceDark, RoundedCornerShape(16.dp))
                                        .clickable {
                                            player?.seekToDefaultPosition(index)
                                            player?.play()
                                            selectedTab = 4
                                        }.padding(13.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(Modifier.size(42.dp).background(Color(0xFF29213D), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                                        Icon(if (isCurrent && isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = null, tint = Violet)
                                    }
                                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                        Text(item.mediaMetadata.title?.toString() ?: "Неизвестный трек", color = if (isCurrent) Violet else TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp, fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal)
                                        Text(if (isCurrent) "Сейчас играет" else "Трек ${index + 1}", color = TextMuted, fontSize = 10.sp)
                                    }
                                    if (isCurrent) Text("NOW", color = Violet, fontSize = 9.sp, letterSpacing = 1.sp)
                                }
                            }
                        }
                    }
                }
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
                                                    MediaItem.Builder().setUri(item.uri).setMediaId(item.uri.toString())
                                                        .setMediaMetadata(MediaMetadata.Builder().setTitle(item.title).build())
                                                        .build()
                                                }, index, 0L)
                                                player.prepare()
                                                player.play()
                                            }
                                        }.padding(13.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TrackArtwork(track.artworkPath, Modifier.size(48.dp))
                                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                        Text(track.title, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp)
                                        Text(
                                            listOf(track.artist.ifBlank { "Неизвестный исполнитель" }, if (track.durationMs > 0L) formatTime(track.durationMs) else null).filterNotNull().joinToString(" · "),
                                            color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 10.sp
                                        )
                                    }
                                    IconButton(onClick = { addTrackUri = track.uri.toString() }) {
                                        Icon(Icons.Default.PlaylistAdd, contentDescription = "Добавить в плейлист", tint = TextMuted)
                                    }
                                    IconButton(onClick = {
                                        scope.launch {
                                            if (track.uri.toString() in favoriteUris) dao.removeFavorite(track.uri.toString())
                                            else dao.addFavorite(FavoriteEntity(trackUri = track.uri.toString()))
                                        }
                                    }) {
                                        Icon(Icons.Default.FavoriteBorder, contentDescription = "В избранное", tint = if (track.uri.toString() in favoriteUris) Violet else TextMuted)
                                    }
                                    Icon(Icons.Default.PlayArrow, contentDescription = "Воспроизвести", tint = Violet)
                                }
                            }
                        }
                    }
                }
                2 -> {
                    Text("Онлайн-каталог", fontSize = 25.sp, fontWeight = FontWeight.Bold)
                    Text("Jamendo · независимая музыка", color = TextMuted, fontSize = 12.sp)
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = catalogQuery,
                        onValueChange = { catalogQuery = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Трек или исполнитель") },
                        placeholder = { Text("Например, electronic, ambient…") },
                        trailingIcon = {
                            IconButton(onClick = { searchCatalog() }, enabled = !catalogLoading) {
                                Icon(Icons.Default.Search, contentDescription = "Искать", tint = Violet)
                            }
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Violet,
                            unfocusedBorderColor = Color(0xFF393442),
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedLabelColor = Violet,
                            unfocusedLabelColor = TextMuted,
                            cursorColor = Violet
                        )
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = jamendoClientId,
                        onValueChange = {
                            jamendoClientId = it
                            catalogPrefs.edit().putString("client_id", it).apply()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Jamendo Client ID") },
                        supportingText = { Text("Тестовый ID уже заполнен. Для публикации укажи собственный ID.", color = TextMuted) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Violet,
                            unfocusedBorderColor = Color(0xFF393442),
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedLabelColor = Violet,
                            unfocusedLabelColor = TextMuted
                        )
                    )
                    Spacer(Modifier.height(10.dp))
                    FilledTonalButton(
                        onClick = { searchCatalog() },
                        enabled = !catalogLoading && catalogQuery.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (catalogLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("Ищем…")
                        } else {
                            Icon(Icons.Default.Search, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Найти музыку")
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Text("КАТАЛОГ JAMENDO", color = TextMuted, fontSize = 10.sp, letterSpacing = 1.4.sp)
                    Spacer(Modifier.height(8.dp))
                    if (catalogError != null) {
                        Text(catalogError!!, color = if (catalogSearched) Color(0xFFFFB4AB) else TextMuted, fontSize = 12.sp)
                    }
                    if (catalogTracks.isNotEmpty()) {
                        LazyColumn(
                            modifier = Modifier.weight(1f, fill = false),
                            contentPadding = PaddingValues(bottom = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(9.dp)
                        ) {
                            itemsIndexed(catalogTracks, key = { _, track -> track.id }) { _, track ->
                                Row(
                                    Modifier.fillMaxWidth()
                                        .background(SurfaceDark, RoundedCornerShape(17.dp))
                                        .clickable {
                                            val item = MediaItem.Builder()
                                                .setUri(track.streamUrl)
                                                .setMediaId("jamendo:${track.id}")
                                                .setMediaMetadata(
                                                    MediaMetadata.Builder()
                                                        .setTitle(track.title)
                                                        .setArtist(track.artist)
                                                        .setAlbumTitle(track.album)
                                                        .setArtworkUri(track.artworkUrl?.let(Uri::parse))
                                                        .build()
                                                ).build()
                                            controller?.setMediaItem(item)
                                            controller?.prepare()
                                            controller?.play()
                                            selectedTab = 4
                                        }
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AsyncImage(
                                        model = track.artworkUrl,
                                        contentDescription = "Обложка ${track.title}",
                                        modifier = Modifier.size(54.dp).background(Color(0xFF29213D), RoundedCornerShape(12.dp))
                                    )
                                    Column(Modifier.weight(1f).padding(horizontal = 11.dp)) {
                                        Text(track.title, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(track.artist, color = TextMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            "${formatTime(track.durationSeconds * 1000L)} · Jamendo",
                                            color = Violet,
                                            fontSize = 10.sp
                                        )
                                    }
                                    Icon(Icons.Default.PlayArrow, contentDescription = "Слушать", tint = Violet)
                                }
                                track.licenseUrl?.let { license ->
                                    Text(
                                        "Лицензия: ${license.substringAfterLast('/').ifBlank { "Creative Commons" }}",
                                        modifier = Modifier.padding(start = 66.dp, top = 2.dp),
                                        color = TextMuted,
                                        fontSize = 9.sp,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    } else if (!catalogLoading && !catalogSearched && catalogError == null) {
                        Text("Ищи треки и запускай воспроизведение прямо из каталога. Потоковое аудио загружается с серверов Jamendo.", color = TextMuted, fontSize = 13.sp)
                    }
                    Text("Источник: Jamendo. Условия лицензии каждого трека определяет автор.", color = TextMuted, fontSize = 9.sp)
                }
                else -> {
                    VYORAGlassPanel(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(26.dp)) {
                    Column(Modifier.fillMaxWidth().padding(22.dp)) {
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
                        Row(Modifier.fillMaxWidth().clickable { selectedTab = when (index) { 0 -> 7; 1 -> 6; else -> 8 } }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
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
            }

            Spacer(Modifier.weight(1f, fill = false))
            if (controller != null && (currentIndex >= 0 || isPlaying)) {
                VYORAGlassPanel(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp).clickable { selectedTab = 4 },
                    shape = RoundedCornerShape(17.dp)
                ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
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
            }
            Spacer(Modifier.height(10.dp))
            VYORAGlassPanel(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(21.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(vertical = 11.dp, horizontal = 5.dp),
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
    if (showCreatePlaylist) {
        AlertDialog(
            onDismissRequest = { showCreatePlaylist = false },
            title = { Text("Новый плейлист") },
            text = { OutlinedTextField(value = playlistName, onValueChange = { playlistName = it }, singleLine = true, label = { Text("Название") }) },
            confirmButton = {
                TextButton(onClick = {
                    val name = playlistName.trim()
                    if (name.isNotEmpty()) scope.launch {
                        dao.createPlaylist(PlaylistEntity(name = name))
                        showCreatePlaylist = false
                    }
                }, enabled = playlistName.isNotBlank()) { Text("Создать") }
            },
            dismissButton = { TextButton(onClick = { showCreatePlaylist = false }) { Text("Отмена") } }
        )
    }
    addTrackUri?.let { uri ->
        AlertDialog(
            onDismissRequest = { addTrackUri = null },
            title = { Text("Добавить в плейлист") },
            text = {
                Column {
                    if (playlists.isEmpty()) Text("Сначала создай плейлист.")
                    playlists.forEach { playlist ->
                        TextButton(onClick = {
                            scope.launch {
                                val count = dao.playlistTrackCount(playlist.id)
                                dao.addTrackToPlaylist(PlaylistTrackEntity(playlistId = playlist.id, trackUri = uri, position = count))
                                addTrackUri = null
                            }
                        }) { Text(playlist.name) }
                    }
                    TextButton(onClick = { addTrackUri = null; showCreatePlaylist = true }) { Text("＋ Создать плейлист") }
                }
            },
            confirmButton = { TextButton(onClick = { addTrackUri = null }) { Text("Закрыть") } }
        )
    }

}
}

@Composable
private fun TrackArtwork(path: String?, modifier: Modifier = Modifier) {
    val bitmap = remember(path) {
        path?.let { runCatching { BitmapFactory.decodeFile(it)?.asImageBitmap() }.getOrNull() }
    }
    if (bitmap != null) {
        Image(bitmap = bitmap, contentDescription = "Обложка альбома", modifier = modifier, contentScale = androidx.compose.ui.layout.ContentScale.Crop)
    } else {
        Box(modifier.background(Color(0xFF29213D), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.LibraryMusic, contentDescription = null, tint = Violet)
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

private fun formatTime(milliseconds: Long): String {
    val totalSeconds = milliseconds.coerceAtLeast(0L) / 1000L
    return "%d:%02d".format(totalSeconds / 60L, totalSeconds % 60L)
}
