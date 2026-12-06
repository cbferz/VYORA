package com.vyora.music.catalog

import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class CatalogTrack(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationSeconds: Int,
    val artworkUrl: String?,
    val streamUrl: String,
    val licenseUrl: String?,
    val pageUrl: String?
)

object InternetArchiveCatalog {
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .callTimeout(35, TimeUnit.SECONDS)
        .build()

    fun search(query: String, page: Int = 1): List<CatalogTrack> {
        val term = query.trim()
        if (term.isBlank()) return emptyList()
        val safeTerm = term.replace("\\", " ").replace("\"", " ").take(100)
        val searchQuery = "mediatype:audio AND (title:\"$safeTerm\" OR creator:\"$safeTerm\")"
        val url = HttpUrl.Builder()
            .scheme("https")
            .host("archive.org")
            .addPathSegment("advancedsearch.php")
            .addQueryParameter("q", searchQuery)
            .addQueryParameter("fl[]", "identifier")
            .addQueryParameter("fl[]", "title")
            .addQueryParameter("fl[]", "creator")
            .addQueryParameter("fl[]", "year")
            .addQueryParameter("fl[]", "licenseurl")
            .addQueryParameter("rows", "20")
            .addQueryParameter("page", page.toString())
            .addQueryParameter("output", "json")
            .build()
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "VYORA/0.0.2 (Android music catalog)")
            .header("Accept", "application/json")
            .build()

        val responseBody = client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("Internet Archive: HTTP ${response.code}")
            response.body?.string().orEmpty()
        }
        val docs = JSONObject(responseBody).optJSONObject("response")?.optJSONArray("docs")
            ?: return emptyList()

        return buildList {
            for (index in 0 until docs.length()) {
                val doc = docs.optJSONObject(index) ?: continue
                val identifier = doc.optString("identifier")
                if (identifier.isBlank()) continue
                val metadataRequest = Request.Builder()
                    .url("https://archive.org/metadata/${encodePath(identifier)}")
                    .header("User-Agent", "VYORA/0.0.2 (Android music catalog)")
                    .build()
                val metadataBody = runCatching {
                    client.newCall(metadataRequest).execute().use { response ->
                        if (!response.isSuccessful) return@use null
                        response.body?.string()
                    }
                }.getOrNull() ?: continue

                val metadata = runCatching { JSONObject(metadataBody) }.getOrNull() ?: continue
                val itemMetadata = metadata.optJSONObject("metadata") ?: continue
                val rights = itemMetadata.optString("rights")
                val license = itemMetadata.optString("licenseurl")
                    .takeIf { it.startsWith("https://") }
                val licenseText = (license.orEmpty() + " " + rights).lowercase()
                val hasRecognizedLicense =
                    licenseText.contains("creativecommons.org") ||
                    licenseText.contains("publicdomain") ||
                    licenseText.contains("public domain")
                if (!hasRecognizedLicense) continue

                val files = metadata.optJSONArray("files") ?: continue
                var audioFile: String? = null
                for (fileIndex in 0 until files.length()) {
                    val file = files.optJSONObject(fileIndex) ?: continue
                    val name = file.optString("name")
                    val format = file.optString("format").lowercase()
                    val isAudio = name.endsWith(".mp3", true) ||
                        name.endsWith(".ogg", true) ||
                        name.endsWith(".flac", true) ||
                        name.endsWith(".m4a", true)
                    val isDerivative = name.contains("_meta", true) ||
                        name.contains("thumb", true) ||
                        name.endsWith(".torrent", true)
                    if (isAudio && !isDerivative && file.optString("source") == "original") {
                        audioFile = name
                        break
                    }
                    if (audioFile == null && isAudio && !isDerivative &&
                        (format.contains("mp3") || format.contains("ogg") || format.contains("flac"))) {
                        audioFile = name
                    }
                }
                val fileName = audioFile ?: continue
                val encodedFile = encodePath(fileName)
                val streamUrl = "https://archive.org/download/${encodePath(identifier)}/$encodedFile"
                val creator = when (val value = doc.opt("creator")) {
                    is org.json.JSONArray -> (0 until value.length()).joinToString(", ") { value.optString(it) }
                    null -> ""
                    JSONObject.NULL -> ""
                    else -> value.toString()
                }
                val duration = filesDuration(files, fileName)
                add(
                    CatalogTrack(
                        id = identifier,
                        title = doc.optString("title").ifBlank { identifier },
                        artist = creator.ifBlank { "Автор не указан" },
                        album = "",
                        durationSeconds = duration,
                        artworkUrl = "https://archive.org/services/img/${encodePath(identifier)}",
                        streamUrl = streamUrl,
                        licenseUrl = license,
                        pageUrl = "https://archive.org/details/${encodePath(identifier)}"
                    )
                )
            }
        }
    }

    private fun filesDuration(files: org.json.JSONArray, selectedName: String): Int {
        for (index in 0 until files.length()) {
            val file = files.optJSONObject(index) ?: continue
            if (file.optString("name") == selectedName) {
                val value = file.optString("length").toDoubleOrNull() ?: return 0
                return value.toInt().coerceAtLeast(0)
            }
        }
        return 0
    }

    private fun encodePath(value: String): String =
        URLEncoder.encode(value, Charsets.UTF_8.name()).replace("+", "%20")
}
