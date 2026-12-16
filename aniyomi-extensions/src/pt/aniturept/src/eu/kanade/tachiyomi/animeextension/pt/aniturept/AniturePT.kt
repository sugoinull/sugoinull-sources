package eu.kanade.tachiyomi.animeextension.pt.aniturept

import android.util.Base64
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.lib.bloggerextractor.BloggerExtractor
import eu.kanade.tachiyomi.lib.doodextractor.DoodExtractor
import eu.kanade.tachiyomi.lib.streamwishextractor.StreamWishExtractor
import eu.kanade.tachiyomi.multisrc.dooplay.DooPlay
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.util.asJsoup
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.Request
import okhttp3.Response
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class AniturePT : DooPlay("pt-BR", "Aniture PT - SugoiNull", "https://aniture-pt.com.br") {

    private val json by lazy {
        Json { ignoreUnknownKeys = true }
    }

    override val fetchGenres = false

    override val latestUpdatesPath = "episodios"

    override val prefQualityValues = arrayOf("360p", "480p", "720p", "1080p")
    override val prefQualityEntries = prefQualityValues

    private val bloggerExtractor by lazy { BloggerExtractor(client) }
    private val streamWishExtractor by lazy { StreamWishExtractor(client, headers) }
    private val doodExtractor by lazy { DoodExtractor(client) }

    override fun popularAnimeSelector() = "div#archive-content article.item > div.poster"

    override fun popularAnimeNextPageSelector() = "div.resppages > a > span.fa-chevron-right"

    override fun popularAnimeRequest(page: Int): Request {
        val url = if (page == 1) {
            "$baseUrl/animes-e-desenhos/"
        } else {
            "$baseUrl/animes-e-desenhos/page/$page/"
        }
        return GET(url, headers)
    }

    override fun videoListParse(response: Response): List<Video> {
        val document = response.asJsoup()
        val players = document.select("li.dooplay_player_option[data-post][data-type][data-nume]")
            .ifEmpty { document.select("ul#playeroptionsul li[data-post][data-type][data-nume]") }

        return players.flatMap(::getPlayerVideos).distinctBy { it.url }
    }

    private fun getPlayerVideos(player: Element): List<Video> {
        val post = player.attr("data-post")
        val type = player.attr("data-type")
        val nume = player.attr("data-nume")
        if (post.isBlank() || type.isBlank() || nume.isBlank()) return emptyList()

        val rawEmbed = runCatching {
            client.newCall(GET("$baseUrl/wp-json/dooplayer/v2/$post/$type/$nume", headers))
                .execute()
                .use { res ->
                    val body = res.body.string()
                    json.decodeFromString<PlayerResponse>(body).embed_url
                }
        }.getOrNull() ?: return emptyList()

        val embedUrl = normalizeEmbedUrl(rawEmbed) ?: return emptyList()

        val serverName = player.selectFirst("span.title")?.text()?.takeIf { it.isNotBlank() }
            ?: player.text().trim().ifBlank { "Server" }

        return when {
            embedUrl.contains("blogger.com", ignoreCase = true) -> {
                runCatching {
                    bloggerExtractor.videosFromUrl(embedUrl, headers)
                }.getOrDefault(emptyList())
            }
            embedUrl.startsWith("https://dood", ignoreCase = true) ||
                embedUrl.startsWith("http://dood", ignoreCase = true) -> {
                runCatching {
                    listOfNotNull(doodExtractor.videoFromUrl(embedUrl, serverName, redirect = false))
                }.getOrDefault(emptyList())
            }
            embedUrl.contains("byselapuix.com", ignoreCase = true) ||
                embedUrl.contains("streamwish", ignoreCase = true) ||
                embedUrl.contains("vidhide", ignoreCase = true) -> {
                val byseVideos = byseVideosFromUrl(embedUrl, serverName)
                byseVideos.ifEmpty {
                    runCatching {
                        streamWishExtractor.videosFromUrl(embedUrl) { quality -> "$serverName - $quality" }
                    }.getOrDefault(emptyList())
                }
            }
            else -> {
                runCatching {
                    streamWishExtractor.videosFromUrl(embedUrl) { quality -> "$serverName - $quality" }
                }.getOrDefault(emptyList())
            }
        }
    }

    private fun normalizeEmbedUrl(raw: String): String? {
        val unescaped = raw.replace("\\/", "/").trim()
        val extracted = if (unescaped.contains("<iframe", ignoreCase = true)) {
            Jsoup.parseBodyFragment(unescaped).selectFirst("iframe[src]")?.attr("src").orEmpty()
        } else {
            unescaped
        }.trim()
        if (extracted.isBlank()) return null
        return extracted.replace(Regex("^//"), "https://")
    }

    private fun byseVideosFromUrl(embedUrl: String, serverName: String): List<Video> {
        val videoId = Regex("/e/([^/?#]+)").find(embedUrl)?.groupValues?.getOrNull(1)
            ?: return emptyList()

        val byseHeaders = headers.newBuilder()
            .set("Referer", "https://byselapuix.com/")
            .set("Origin", "https://byselapuix.com")
            .build()

        val encrypted = runCatching {
            client.newCall(GET("https://byselapuix.com/api/videos/$videoId", byseHeaders))
                .execute()
                .use { res ->
                    if (!res.isSuccessful) return@use null
                    json.decodeFromString<ByseVideoResponse>(res.body.string()).playback
                }
        }.getOrNull() ?: return emptyList()

        val playback = decryptBysePlayback(encrypted) ?: return emptyList()

        return playback.sources.mapNotNull { source ->
            val srcUrl = source.url?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val qualityLabel = source.label?.trim()?.takeIf { it.isNotEmpty() }
                ?: source.quality?.trim()?.takeIf { it.isNotEmpty() }?.uppercase(Locale.ROOT)
                ?: source.height?.let { "${it}p" }
                ?: "Auto"
            Video(srcUrl, "$serverName - $qualityLabel", srcUrl, headers = byseHeaders)
        }
    }

    private fun decryptBysePlayback(playback: ByseEncryptedPlayback): BysePlayback? {
        return runCatching {
            var keyBytes = ByteArray(0)
            for (part in playback.key_parts) {
                keyBytes += decodeBase64Url(part)
            }
            val ivBytes = decodeBase64Url(playback.iv)
            val payloadBytes = decodeBase64Url(playback.payload)

            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, ivBytes))
            val decrypted = cipher.doFinal(payloadBytes).decodeToString()
            json.decodeFromString<BysePlayback>(decrypted)
        }.getOrNull()
    }

    private fun decodeBase64Url(value: String): ByteArray {
        var normalized = value.replace('-', '+').replace('_', '/')
        val pad = (4 - (normalized.length % 4)) % 4
        if (pad > 0) {
            normalized += "=".repeat(pad)
        }
        return Base64.decode(normalized, Base64.DEFAULT)
    }

    @Serializable
    data class PlayerResponse(
        val embed_url: String = "",
    )

    @Serializable
    data class ByseVideoResponse(
        val playback: ByseEncryptedPlayback? = null,
    )

    @Serializable
    data class ByseEncryptedPlayback(
        val iv: String,
        val payload: String,
        val key_parts: List<String>,
    )

    @Serializable
    data class BysePlayback(
        val sources: List<ByseSource> = emptyList(),
    )

    @Serializable
    data class ByseSource(
        val quality: String? = null,
        val label: String? = null,
        val url: String? = null,
        val height: Int? = null,
    )
}
