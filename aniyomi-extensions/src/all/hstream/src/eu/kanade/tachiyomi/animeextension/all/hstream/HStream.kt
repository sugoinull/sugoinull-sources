package eu.kanade.tachiyomi.animeextension.all.hstream

import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.animesource.online.ParsedAnimeHttpSource
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.POST
import eu.kanade.tachiyomi.util.asJsoup
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Headers
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import uy.kohesive.injekt.injectLazy
import java.net.URLDecoder
import java.net.URLEncoder

class HStream : ParsedAnimeHttpSource() {

    override val name = "HStream - SugoiNull"

    override val baseUrl = "https://hstream.moe"

    override val lang = "all"

    override val supportsLatest = true

    override val client: OkHttpClient = network.client.newBuilder().build()

    private val json: Json by injectLazy()

    override fun headersBuilder(): Headers.Builder {
        return super.headersBuilder()
            .add("Referer", "$baseUrl/")
            .add("Origin", baseUrl)
            .add("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36")
    }

    // ============================== Popular Anime ==============================
    override fun popularAnimeRequest(page: Int): Request {
        val url = if (page == 1) {
            "$baseUrl/search?order=most-viewed"
        } else {
            "$baseUrl/search?order=most-viewed&page=$page"
        }
        return GET(url, headers)
    }

    override fun popularAnimeSelector(): String =
        "div[wire\\:key^=episode-] a[href*=\"/hentai/\"], a.stream-item, div.anime-card a[href*=\"/hentai/\"]"

    override fun popularAnimeFromElement(element: Element): SAnime {
        val anime = SAnime.create()
        val href = element.attr("href").ifEmpty { element.selectFirst("a")?.attr("href").orEmpty() }
        anime.setUrlWithoutDomain(href)

        val imgEl = element.selectFirst("img")
        val titleEl = element.selectFirst("h3, h2, .title, .name, span.font-bold")
        anime.title = titleEl?.text()?.trim().orEmpty()
            .ifBlank { imgEl?.attr("alt")?.trim().orEmpty() }
            .ifBlank { element.text().trim().take(80) }

        anime.thumbnail_url = imgEl?.extractAbsoluteImg()
        return anime
    }

    override fun popularAnimeNextPageSelector(): String =
        "a[rel=next], button[wire\\:click*=nextPage], nav[role=navigation] button[aria-label*=Next], a:contains(Next), .pagination a.next"

    // ============================== Latest Updates ==============================
    override fun latestUpdatesRequest(page: Int): Request {
        val url = if (page == 1) {
            "$baseUrl/search?order=recently-uploaded"
        } else {
            "$baseUrl/search?order=recently-uploaded&page=$page"
        }
        return GET(url, headers)
    }

    override fun latestUpdatesSelector(): String = popularAnimeSelector()

    override fun latestUpdatesFromElement(element: Element): SAnime = popularAnimeFromElement(element)

    override fun latestUpdatesNextPageSelector(): String = popularAnimeNextPageSelector()

    // ============================== Search Anime ==============================
    override fun searchAnimeRequest(page: Int, query: String, filters: AnimeFilterList): Request {
        val encodedQuery = URLEncoder.encode(query.trim(), "UTF-8")
        val url = if (page == 1) {
            "$baseUrl/search?search=$encodedQuery"
        } else {
            "$baseUrl/search?search=$encodedQuery&page=$page"
        }
        return GET(url, headers)
    }

    override fun searchAnimeSelector(): String = popularAnimeSelector()

    override fun searchAnimeFromElement(element: Element): SAnime = popularAnimeFromElement(element)

    override fun searchAnimeNextPageSelector(): String = popularAnimeNextPageSelector()

    // ============================== Anime Details ==============================
    override fun animeDetailsParse(document: Document): SAnime {
        val anime = SAnime.create()
        anime.title = document.selectFirst("h1 a, h1, .anime-title")?.text()?.trim().orEmpty()
            .ifBlank { document.title().substringBefore("-").trim() }

        val imgEl = document.selectFirst(
            "img[src*=\"/cover-\"], img[src*=\"/gallery-\"], img.cover, img.poster, div.poster img",
        )
        anime.thumbnail_url = imgEl?.extractAbsoluteImg()

        val descEl = document.selectFirst(".description, .synopsis, div.summary, p.text-sm")
        anime.description = descEl?.text()?.trim().orEmpty()
            .ifBlank { document.selectFirst("meta[name=description]")?.attr("content")?.trim().orEmpty() }

        val genreEls = document.select("a[href*=\"tags\"], a[href*=\"studios\"]")
        anime.genre = genreEls.eachText().map { it.trim() }.filter { it.isNotBlank() }.distinct().joinToString()

        anime.status = SAnime.COMPLETED
        return anime
    }

    // ============================== Episode List ==============================
    override fun episodeListParse(response: Response): List<SEpisode> {
        val document = response.asJsoup()
        val currentUrl = response.request.url.toString()
        val currentSlug = currentUrl.substringAfter("/hentai/").substringBefore("?").trim('/')
        val seriesBaseSlug = currentSlug.replace(TRAILING_EP_REGEX, "")

        val episodes = mutableListOf<SEpisode>()
        val episodeElements = document.select("a[href*=\"/hentai/\"]")

        for (el in episodeElements) {
            val href = el.attr("abs:href").ifBlank { el.attr("href") }
            val slug = href.substringAfter("/hentai/").substringBefore("?").trim('/')
            val epMatch = TRAILING_EP_REGEX.find(slug) ?: continue
            val candidateBase = slug.replace(TRAILING_EP_REGEX, "")
            if (seriesBaseSlug.isNotBlank() && candidateBase != seriesBaseSlug) continue

            val epNum = epMatch.groupValues[1].toFloatOrNull() ?: continue
            val ep = SEpisode.create().apply {
                setUrlWithoutDomain(href)
                episode_number = epNum
                name = el.selectFirst("h3, .title")?.text()?.trim().orEmpty()
                    .ifBlank { "Episódio ${epMatch.groupValues[1]}" }
            }
            episodes.add(ep)
        }

        val currentEpMatch = TRAILING_EP_REGEX.find(currentSlug)
        val currentEpNum = currentEpMatch?.groupValues?.getOrNull(1)?.toFloatOrNull() ?: 1f
        val hasCurrent = episodes.any { it.url.trimEnd('/') == "/hentai/$currentSlug" }
        if (!hasCurrent) {
            episodes.add(
                SEpisode.create().apply {
                    setUrlWithoutDomain(currentUrl)
                    episode_number = currentEpNum
                    name = "Episódio ${currentEpMatch?.groupValues?.getOrNull(1) ?: "1"}"
                },
            )
        }

        return episodes
            .distinctBy { it.url.trimEnd('/') }
            .sortedByDescending { it.episode_number }
    }

    override fun episodeListSelector(): String = throw UnsupportedOperationException("Not used")

    override fun episodeFromElement(element: Element): SEpisode = throw UnsupportedOperationException("Not used")

    // ============================== Video Resolution ==============================
    override fun videoListParse(response: Response): List<Video> {
        val pageUrl = response.request.url
        val document = response.asJsoup()
        val videoList = mutableListOf<Video>()
        val streamHeaders = headersBuilder()
            .set("Referer", "$baseUrl/")
            .set("Origin", baseUrl)
            .build()

        // 1. Endpoint moderno /player/api (Laravel com cookie XSRF-TOKEN -> header X-XSRF-TOKEN)
        val episodeId = document.selectFirst("input#e_id")?.attr("value")
        val xsrfToken = extractXsrfToken(response)
        val csrfToken = document.selectFirst("meta[name=csrf-token]")?.attr("content")
            ?: document.selectFirst("script[data-csrf]")?.attr("data-csrf")
            ?: ""

        if (!episodeId.isNullOrBlank()) {
            val playerHeaders = headers.newBuilder()
                .set("Referer", pageUrl.toString())
                .set("Origin", baseUrl)
                .set("Accept", "application/json")
                .set("X-Requested-With", "XMLHttpRequest")
                .apply {
                    if (!xsrfToken.isNullOrBlank()) {
                        set("X-XSRF-TOKEN", xsrfToken)
                    }
                    if (csrfToken.isNotBlank()) {
                        set("X-CSRF-TOKEN", csrfToken)
                    }
                }
                .build()

            val body = """{"episode_id":$episodeId}""".toRequestBody("application/json".toMediaType())
            runCatching {
                client.newCall(POST("$baseUrl/player/api", playerHeaders, body)).execute().use { apiRes ->
                    if (!apiRes.isSuccessful) return@use
                    val jsonStr = apiRes.body.string()
                    val jsonObj = json.decodeFromString<JsonObject>(jsonStr)
                    val streamUrl = jsonObj["stream_url"]?.jsonPrimitive?.contentOrNull?.trim('/')
                    val domains = jsonObj["stream_domains"]?.jsonArray
                        ?.mapNotNull { it.jsonPrimitive.contentOrNull?.trimEnd('/') }
                        ?: emptyList()
                    val hasUhd = jsonObj["interpolated_uhd"]?.jsonPrimitive?.intOrNull == 1
                    val domain = domains.firstOrNull()

                    if (domain != null && !streamUrl.isNullOrBlank()) {
                        val basePath = "$domain/$streamUrl/"
                        val mpdUrl2160 = "${basePath}2160/manifest.mpd"
                        val mpdUrl1080 = "${basePath}1080/manifest.mpd"
                        val mpdUrl720 = "${basePath}720/manifest.mpd"
                        val mp4Url720 = "${basePath}x264.720p.mp4"

                        if (hasUhd) {
                            videoList.add(Video(mpdUrl2160, "2160p 4K (DASH)", mpdUrl2160, headers = streamHeaders))
                        }
                        videoList.add(Video(mpdUrl1080, "1080p (DASH)", mpdUrl1080, headers = streamHeaders))
                        videoList.add(Video(mpdUrl720, "720p (DASH)", mpdUrl720, headers = streamHeaders))
                        videoList.add(Video(mp4Url720, "720p (MP4)", mp4Url720, headers = streamHeaders))
                    }
                }
            }
        }

        // 2. Fallback para regex legado no HTML se a API falhar
        if (videoList.isEmpty()) {
            val html = document.html()
            val match = LEGACY_STREAM_REGEX.find(html)
            val basePath = match?.value

            if (basePath != null) {
                val mp4Url = "${basePath}x264.720p.mp4"
                val mpdUrl = "${basePath}720/manifest.mpd"

                videoList.add(Video(mp4Url, "720p (MP4)", mp4Url, headers = streamHeaders))
                videoList.add(Video(mpdUrl, "720p (DASH)", mpdUrl, headers = streamHeaders))
            }
        }

        return videoList.distinctBy { it.url }
    }

    private fun extractXsrfToken(response: Response): String? {
        val fromHeader = response.headers("Set-Cookie")
            .firstOrNull { it.startsWith("XSRF-TOKEN=") }
            ?.substringAfter("XSRF-TOKEN=")
            ?.substringBefore(";")
            ?.takeIf { it.isNotBlank() }

        val rawToken = fromHeader ?: client.cookieJar
            .loadForRequest(response.request.url)
            .firstOrNull { it.name == "XSRF-TOKEN" }
            ?.value

        return rawToken?.let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }
    }

    private fun Element.extractAbsoluteImg(): String? {
        val raw = when {
            hasAttr("data-src") -> attr("abs:data-src")
            hasAttr("src") -> attr("abs:src")
            hasAttr("srcset") -> attr("srcset").substringBefore(" ")
            else -> ""
        }.trim()
        return when {
            raw.isBlank() -> null
            raw.startsWith("http://") || raw.startsWith("https://") -> raw
            raw.startsWith("//") -> "https:$raw"
            raw.startsWith("/") -> "$baseUrl$raw"
            else -> "$baseUrl/$raw"
        }
    }

    override fun videoListSelector(): String = throw UnsupportedOperationException("Not used")

    override fun videoFromElement(element: Element): Video = throw UnsupportedOperationException("Not used")

    override fun videoUrlParse(document: Document): String = throw UnsupportedOperationException("Not used")

    private companion object {
        val TRAILING_EP_REGEX = Regex("""-(\d+)$""")
        val LEGACY_STREAM_REGEX = Regex("""https://[a-z0-9-]+\.[a-z0-9-]+\.xyz/[^"'\s)]+/E\d+/""")
    }
}
