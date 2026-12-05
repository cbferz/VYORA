package com.vyora.music.data

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

data class ExtractedAudioMetadata(
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val artworkPath: String?
)

object AudioMetadataExtractor {
    suspend fun extract(context: Context, uri: Uri, fallbackTitle: String): ExtractedAudioMetadata =
        withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                    ?.trim()?.takeIf(String::isNotEmpty) ?: fallbackTitle.substringBeforeLast('.', fallbackTitle)
                val artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                    ?.trim().orEmpty()
                val album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                    ?.trim().orEmpty()
                val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
                val artworkPath = retriever.embeddedPicture?.let { bytes ->
                    runCatching {
                        val directory = File(context.filesDir, "artwork").apply { mkdirs() }
                        val key = MessageDigest.getInstance("SHA-256")
                            .digest(uri.toString().toByteArray())
                            .joinToString("") { "%02x".format(it) }
                        val target = File(directory, "$key.img")
                        if (!target.exists()) target.writeBytes(bytes)
                        target.absolutePath
                    }.getOrNull()
                }
                ExtractedAudioMetadata(title, artist, album, duration, artworkPath)
            } catch (_: Exception) {
                ExtractedAudioMetadata(fallbackTitle.substringBeforeLast('.', fallbackTitle), "", "", 0L, null)
            } finally {
                runCatching { retriever.release() }
            }
        }
}
