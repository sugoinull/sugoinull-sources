package eu.kanade.tachiyomi.lib.bloggerextractor

import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.network.GET
import okhttp3.Headers
import okhttp3.OkHttpClient

class BloggerExtractor(private val client: OkHttpClient) {
    fun videosFromUrl(url: String, headers: Headers, suffix: String = ""): List<Video> {
        val body = client.newCall(GET(url, headers)).execute().use { it.body.string() }
        if (body.contains("errorContainer")) return emptyList()

        val videoHeaders = headers.newBuilder()
            .set("Referer", "https://www.blogger.com/")
            .build()

        // 1. Formato legado: "streams":[{"play_url":"...","format_id":22}]
        val legacyVideos = if (body.contains("\"streams\":[")) {
            body.substringAfter("\"streams\":[")
                .substringBefore("]")
                .split("},")
                .mapNotNull { entry ->
                    val videoUrl = entry.substringAfter("\"play_url\":\"", "")
                        .substringBefore('"')
                        .takeIf(String::isNotBlank)
                        ?: return@mapNotNull null
                    val format = entry.substringAfter("\"format_id\":", "").substringBefore('}').trim()
                    Video(videoUrl, "Blogger - ${qualityFromFormat(format)} $suffix".trimEnd(), videoUrl, videoHeaders)
                }
        } else {
            emptyList()
        }
        if (legacyVideos.isNotEmpty()) return legacyVideos.distinctBy { it.url }

        // 2. Formato moderno BloggerVideoPlayerUi (HTML-escaped JSON com googlevideo.com/videoplayback)
        val decoded = body
            .replace("&quot;", "\"")
            .replace("&amp;", "&")
            .replace("\\u003d", "=", ignoreCase = true)
            .replace("\\u0026", "&", ignoreCase = true)
            .replace("\\u002f", "/", ignoreCase = true)
            .replace("\\/", "/")
            .replace("\\\"", "\"")

        return GOOGLEVIDEO_REGEX.findAll(decoded)
            .map { it.value }
            .distinct()
            .mapNotNull { videoUrl ->
                val itag = ITAG_REGEX.find(videoUrl)?.groupValues?.getOrNull(1)
                    ?: return@mapNotNull null
                val quality = qualityFromFormat(itag)
                Video(videoUrl, "Blogger - $quality $suffix".trimEnd(), videoUrl, videoHeaders)
            }
            .sortedByDescending { qualityRank(it.quality) }
            .toList()
    }

    private fun qualityFromFormat(format: String): String = when (format) {
        "7" -> "240p"
        "18" -> "360p"
        "59", "78" -> "480p"
        "22" -> "720p"
        "37" -> "1080p"
        "38" -> "2160p"
        else -> "Auto"
    }

    private fun qualityRank(qualityLabel: String): Int = when {
        "2160p" in qualityLabel -> 2160
        "1080p" in qualityLabel -> 1080
        "720p" in qualityLabel -> 720
        "480p" in qualityLabel -> 480
        "360p" in qualityLabel -> 360
        "240p" in qualityLabel -> 240
        else -> 0
    }

    private companion object {
        val GOOGLEVIDEO_REGEX = Regex("""https://[^"'\s<>\\]+googlevideo\.com/videoplayback[^"'\s<>\\]+""")
        val ITAG_REGEX = Regex("""[?&]itag=(\d+)""")
    }
}
