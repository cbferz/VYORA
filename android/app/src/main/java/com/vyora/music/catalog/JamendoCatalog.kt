package com.vyora.music.catalog

import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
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

object JamendoCatalog {
    // Jamendo documents this public client_id for read-API testing only.
    // Replace it with an application-specific ID before publishing VYORA.
    const val TEST_CLIENT_ID = "709fa152"

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
        .build()

    suspend fun search(query: String, clientId: String, offset: Int = 0): List<CatalogTrack> {
        if (clientId.isBlank()) throw IOException("Укажи Jamendo Client ID.")
        val url = HttpUrl.Builder()
            .scheme("https")
            .host("api.jamendo.com")
            .addPathSegments("v3.0/tracks/")
            .addQueryParameter("client_id", clientId.trim())
            .addQueryParameter("format", "json")
            .addQueryParameter("search", query.trim())
            .addQueryParameter("limit", "30")
            .addQueryParameter("offset", offset.toString())
            .addQueryParameter("audioformat", "mp32")
            .addQueryParameter("include", "licenses")
            .build()
        val request = Request.Builder().url(url).header("Accept", "application/json").build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("Jamendo вернул HTTP ${response.code}.")
            val body = response.body?.string().orEmpty()
            val root = JSONObject(body)
            val headers = root.optJSONObject("headers")
            if (headers?.optString("status") == "error") {
                throw IOException(headers.optString("error_message").ifBlank { "Ошибка каталога Jamendo." })
            }
            val results = root.optJSONArray("results") ?: return emptyList()
            return buildList {
                for (index in 0 until results.length()) {
                    val item = results.optJSONObject(index) ?: continue
                    val stream = item.optString("audio")
                    if (stream.isBlank()) continue
                    add(
                        CatalogTrack(
                            id = item.optString("id"),
                            title = item.optString("name").ifBlank { "Без названия" },
                            artist = item.optString("artist_name").ifBlank { "Неизвестный исполнитель" },
                            album = item.optString("album_name"),
                            durationSeconds = item.optInt("duration"),
                            artworkUrl = item.optString("image").takeIf { it.startsWith("https://") }
                                ?: item.optString("album_image").takeIf { it.startsWith("https://") },
                            streamUrl = stream,
                            licenseUrl = item.optString("license_ccurl").takeIf { it.startsWith("http") },
                            pageUrl = item.optString("shareurl").takeIf { it.startsWith("https://") }
                        )
                    )
                }
            }
        }
    }
}
