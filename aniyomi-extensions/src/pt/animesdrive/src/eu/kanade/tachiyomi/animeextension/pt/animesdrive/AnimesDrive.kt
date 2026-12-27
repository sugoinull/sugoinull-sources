package eu.kanade.tachiyomi.animeextension.pt.animesdrive

import eu.kanade.tachiyomi.animesource.model.AnimesPage
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.lib.bloggerextractor.BloggerExtractor
import eu.kanade.tachiyomi.lib.cloudflareinterceptor.CloudflareInterceptor
import eu.kanade.tachiyomi.multisrc.dooplay.DooPlay
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.util.asJsoup
import okhttp3.FormBody
import okhttp3.Headers
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.net.URLDecoder

class AnimesDrive : DooPlay("pt-BR", "AnimesDrive - SugoiNull", "https://animesdrive.cloud") {

    private val baseClient: OkHttpClient
        get() = network.client

    override val client: OkHttpClient by lazy {
        baseClient.newBuilder()
            .addInterceptor(CloudflareInterceptor(baseClient))
            .build()
    }

    private val bloggerExtractor by lazy { BloggerExtractor(client) }

    override val fetchGenres = false

    override val prefQualityValues = arrayOf("360p", "480p", "720p", "1080p", "Auto")
    override val prefQualityEntries = prefQualityValues

    override fun headersBuilder(): Headers.Builder {
        return super.headersBuilder()
            .add("Origin", baseUrl)
            .add("Accept-Language", "pt-BR,pt;q=0.9,en-US;q=0.8,en;q=0.7")
    }

    override fun popularAnimeRequest(page: Int): Request {
        val url = if (page == 1) {
            "$baseUrl/anime"
        } else {
            "$baseUrl/anime/page/$page"
        }
        return GET(url, headers)
    }

    override fun popularAnimeSelector() = "div.items article.item, article.item.tvshows"

    override fun popularAnimeFromElement(element: Element): SAnime = animeFromElement(element)

    override fun popularAnimeNextPageSelector() =
        "div.pagination a.arrow_pag, div.resppages a:has(span.fa-chevron-right), div.pagination a.next, div.pagination a:has(span.fa-chevron-right), div.pagination a[rel=next]"

    override fun latestUpdatesRequest(page: Int): Request {
        val url = if (page == 1) {
            "$baseUrl/episodio"
        } else {
            "$baseUrl/episodio/page/$page"
        }
        return GET(url, headers)
    }

    override fun latestUpdatesSelector() = popularAnimeSelector()

    override fun latestUpdatesFromElement(element: Element): SAnime = animeFromElement(element)

    override fun searchAnimeSelector() = "div.result-item article, div.result-item, div.items article.item"

    override fun searchAnimeFromElement(element: Element): SAnime = animeFromElement(element)

    override fun searchAnimeParse(response: Response): AnimesPage {
        val document = response.asJsoup()
        val animes = document.select(searchAnimeSelector()).mapNotNull {
            runCatching { animeFromElement(it) }.getOrNull()
        }
        val hasNextPage = document.selectFirst(searchAnimeNextPageSelector()) != null
        return AnimesPage(animes, hasNextPage)
    }

    override fun animeDetailsParse(document: Document): SAnime {
        val doc = getRealAnimeDoc(document)
        val sheader = doc.selectFirst("div.sheader")
        val posterImg = sheader?.selectFirst("div.poster > img") ?: doc.selectFirst("div.poster img")
        val titleText = sheader?.selectFirst("div.data > h1, h1")?.text()?.trim().orEmpty()
            .ifBlank { posterImg?.attr("alt").orEmpty() }
            .ifBlank { doc.title().substringBefore(" - ").trim() }

        val synopsis = doc.selectFirst("div.animeq-single-overview p, div.animeq-single-overview, div#info p, div.wp-content p")
            ?.text()
            ?.trim()
            .orEmpty()

        return SAnime.create().apply {
            setUrlWithoutDomain(doc.location())
            title = titleText
            thumbnail_url = posterImg?.getImageUrlCompat()
            genre = doc.select("div.sgeneros a, .animeq-single-taxonomies a")
                .eachText()
                .distinct()
                .joinToString()
            description = buildString {
                if (synopsis.isNotBlank()) append(synopsis).append("\n")
                doc.selectFirst(additionalInfoSelector)?.let { info ->
                    additionalInfoItems.forEach { item ->
                        info.getInfo(item)?.let(::append)
                    }
                }
            }.trim()
        }
    }

    override fun getSeasonEpisodes(season: Element): List<SEpisode> {
        val seasonName = season.selectFirst("span.se-t")?.text()?.trim().orEmpty().ifBlank { "1" }
        val modernCards = season.select("div.episodios-grid > div.episode-card, div.episode-card")
        if (modernCards.isNotEmpty()) {
            return modernCards.mapNotNull { card ->
                runCatching {
                    val link = card.selectFirst("a[href]") ?: return@mapNotNull null
                    val rawNum = card.attr("data-episode-number").trim()
                        .ifBlank {
                            episodeNumberRegex.find(link.attr("href"))?.groupValues?.last().orEmpty()
                        }
                    val epTitle = card.attr("data-episode-title").trim()
                        .ifBlank { card.selectFirst("h3.episode-title")?.text()?.trim().orEmpty() }
                        .ifBlank { "Episódio ${rawNum.ifBlank { "1" }}" }

                    SEpisode.create().apply {
                        setUrlWithoutDomain(link.attr("href"))
                        episode_number = rawNum.toFloatOrNull() ?: 0F
                        name = if (seasonName != "1" && !epTitle.startsWith("Temporada", ignoreCase = true)) {
                            "$episodeSeasonPrefix $seasonName - $epTitle"
                        } else {
                            epTitle
                        }
                    }
                }.getOrNull()
            }
        }
        return super.getSeasonEpisodes(season)
    }

    override fun videoListParse(response: Response): List<Video> {
        val document = response.asJsoup()
        val videoList = mutableListOf<Video>()

        // 1. animeq-player (player HTML5 nativo + iframes do tema)
        val animeqSection = document.selectFirst("section.animeq-player, div.animeq-player")
        if (animeqSection != null) {
            val serverTabs = animeqSection.select("button.animeq-player__server")
            val serverLabels = serverTabs.map {
                it.attr("data-source-name").ifBlank { it.text().replace("▶", "").trim() }
            }

            // Tags <video class="animeq-player__video"><source src="..."/></video>
            val videoElements = animeqSection.select("video.animeq-player__video")
            videoElements.forEachIndexed { index, videoEl ->
                val sourceEl = videoEl.selectFirst("source[src]")
                val src = sourceEl?.attr("abs:src")?.takeIf { it.isNotBlank() } ?: return@forEachIndexed
                val rawLabel = serverLabels.getOrNull(index) ?: "Servidor ${index + 1}"
                val quality = inferQuality(src, rawLabel)
                videoList.add(Video(src, "$rawLabel - $quality", src, headers = headers))
            }

            // Iframes internos do animeq-player (ex.: Blogger FHD ou embeds HLS)
            val iframes = animeqSection.select("iframe.animeq-player__iframe[src], iframe[src]")
            iframes.forEachIndexed { idx, iframeEl ->
                val iframeSrc = iframeEl.attr("abs:src")
                if (iframeSrc.isNotBlank()) {
                    val labelPrefix = serverLabels.getOrNull(videoElements.size + idx) ?: "Embed ${idx + 1}"
                    if (iframeSrc.contains("blogger.com", ignoreCase = true)) {
                        runCatching {
                            bloggerExtractor.videosFromUrl(iframeSrc, headers, "($labelPrefix)")
                        }.getOrDefault(emptyList()).let(videoList::addAll)
                    } else {
                        val streamUrls = extractStreamUrlsFromIframe(iframeSrc, response.request.url.toString())
                        streamUrls.forEachIndexed { streamIdx, streamUrl ->
                            val label = normalizeServerLabel(labelPrefix, "", idx + 1, streamUrl, streamIdx)
                            videoList.add(Video(streamUrl, label, streamUrl, headers = headers))
                        }
                    }
                }
            }
        }

        // 2. Fallback para DooPlay clássico (posts antigos)
        if (videoList.isEmpty()) {
            val players = document.select(
                "li.dooplay_player_option[data-post][data-type][data-nume], ul#playeroptionsul li[data-post][data-type][data-nume]",
            )

            if (players.isEmpty()) {
                parseFallbackVideos(document, response.request.url.toString()).let(videoList::addAll)
            } else {
                val duplicateCounts = linkedMapOf<String, Int>()
                players.forEach { player ->
                    val rawLabel = player.selectFirst("span.title")?.text().orEmpty().ifBlank {
                        player.text().trim()
                    }
                    val iframeSrc = fetchPlayerIframeUrl(player, response.request.url.toString()) ?: return@forEach
                    if (iframeSrc.contains("blogger.com", ignoreCase = true)) {
                        runCatching {
                            bloggerExtractor.videosFromUrl(iframeSrc, headers, "($rawLabel)")
                        }.getOrDefault(emptyList()).let(videoList::addAll)
                    } else {
                        val videoUrls = extractStreamUrlsFromIframe(iframeSrc, response.request.url.toString())
                        videoUrls.forEachIndexed { index, videoUrl ->
                            val labelKey = rawLabel.ifBlank { "Servidor" }
                            val occurrences = duplicateCounts.getOrDefault(labelKey, 0) + 1
                            duplicateCounts[labelKey] = occurrences
                            val label = normalizeServerLabel(
                                rawLabel = labelKey,
                                serverNumber = player.attr("data-nume"),
                                occurrence = occurrences,
                                streamUrl = videoUrl,
                                streamIndex = index,
                            )
                            videoList.add(Video(videoUrl, label, videoUrl, headers = headers))
                        }
                    }
                }
            }
        }

        return videoList.distinctBy { it.url }
    }

    private fun animeFromElement(element: Element): SAnime {
        val root = element.closest("article") ?: element
        val linkElement = root.selectFirst("a[href]") ?: element.selectFirst("a[href]")
            ?: error("Missing anime link")
        val image = root.selectFirst("img") ?: linkElement.selectFirst("img")
        val title = root.selectFirst("h3, .data > h3, .title")?.text()?.trim()
            .orEmpty()
            .ifBlank { image?.attr("alt").orEmpty() }
            .ifBlank { linkElement.attr("title") }
            .ifBlank { linkElement.text().trim() }
            .ifBlank { linkElement.attr("href").substringAfterLast('/').replace('-', ' ') }

        return SAnime.create().apply {
            setUrlWithoutDomain(linkElement.attr("href"))
            this.title = title
            thumbnail_url = image?.getImageUrlCompat()
        }
    }

    private fun fetchPlayerIframeUrl(player: Element, referer: String): String? {
        val requestBody = FormBody.Builder()
            .add("action", "doo_player_ajax")
            .add("post", player.attr("data-post"))
            .add("nume", player.attr("data-nume"))
            .add("type", player.attr("data-type"))
            .build()

        val ajaxHeaders = headers.newBuilder()
            .set("Referer", referer)
            .set("Origin", baseUrl)
            .add("X-Requested-With", "XMLHttpRequest")
            .build()

        val request = Request.Builder()
            .url("$baseUrl/wp-admin/admin-ajax.php")
            .headers(ajaxHeaders)
            .post(requestBody)
            .build()

        return client.newCall(request).execute().use { ajaxResponse ->
            val body = ajaxResponse.body.string()
            extractIframeSrc(Jsoup.parse(body, baseUrl))
        }
    }

    private fun parseFallbackVideos(document: Document, referer: String): List<Video> {
        val iframeSrc = extractIframeSrc(document) ?: return emptyList()
        if (iframeSrc.contains("blogger.com", ignoreCase = true)) {
            return runCatching {
                bloggerExtractor.videosFromUrl(iframeSrc, headers)
            }.getOrDefault(emptyList())
        }
        val streamUrl = extractStreamUrlsFromIframe(iframeSrc, referer).firstOrNull() ?: return emptyList()
        val label = normalizeServerLabel("Padrão", "", 1, streamUrl, 0)
        return listOf(Video(streamUrl, label, streamUrl, headers = headers))
    }

    private fun extractIframeSrc(document: Document): String? {
        val src = document.selectFirst(
            "iframe.metaframe, #dooplay_player_response iframe, iframe[src*=\"jwplayer\"], iframe[src]",
        )?.attr("src").orEmpty()
        if (src.isBlank()) return null
        return absoluteUrl(src)
    }

    private fun extractStreamUrlsFromIframe(iframeUrl: String, referer: String): List<String> {
        val directSource = iframeUrl.toHttpUrlOrNull()
            ?.queryParameter("source")
            ?.let(::decodeUrl)
            ?.takeIf { it.isNotBlank() }
        if (directSource != null) return listOf(directSource)

        val iframeHeaders = headers.newBuilder()
            .set("Referer", referer)
            .set("Origin", baseUrl)
            .build()

        val iframeRequest = GET(iframeUrl, iframeHeaders)
        val iframeBody = client.newCall(iframeRequest).execute().use { it.body.string() }

        return M3U8_REGEX.findAll(iframeBody)
            .map { decodeEscapes(it.value) }
            .distinct()
            .toList()
    }

    private fun normalizeServerLabel(
        rawLabel: String,
        serverNumber: String,
        occurrence: Int,
        streamUrl: String,
        streamIndex: Int,
    ): String {
        val serverBase = rawLabel.replace(WHITESPACE_REGEX, " ").trim().ifBlank {
            "Servidor ${serverNumber.ifBlank { (streamIndex + 1).toString() }}"
        }
        val uniqueName = if (occurrence > 1) "$serverBase #$occurrence" else serverBase
        val quality = inferQuality(streamUrl, serverBase)
        return "$uniqueName - $quality"
    }

    private fun inferQuality(streamUrl: String, fallback: String): String {
        val lowerUrl = streamUrl.lowercase()
        val lowerFallback = fallback.lowercase()

        return when {
            "1080" in lowerUrl || "1080" in lowerFallback || "fullhd" in lowerFallback || "fhd" in lowerFallback -> "1080p"
            "720" in lowerUrl || "720" in lowerFallback || lowerFallback == "hd" || "hls" in lowerFallback -> "720p"
            "480" in lowerUrl || "480" in lowerFallback || lowerFallback == "sd" -> "480p"
            "360" in lowerUrl || "360" in lowerFallback || "mobile" in lowerFallback || "celular" in lowerFallback -> "360p"
            else -> "Auto"
        }
    }

    private fun absoluteUrl(url: String): String {
        return when {
            url.startsWith("http://") || url.startsWith("https://") -> url
            url.startsWith("//") -> "https:$url"
            url.startsWith("/") -> "$baseUrl$url"
            else -> "$baseUrl/$url"
        }
    }

    private fun decodeUrl(value: String): String = URLDecoder.decode(value, "UTF-8")

    private fun decodeEscapes(value: String): String {
        return value
            .replace("\\/", "/")
            .replace("\\u002F", "/")
            .replace("\\", "")
    }

    private fun Element.getImageUrlCompat(): String? {
        return when {
            hasAttr("data-src") -> attr("abs:data-src")
            hasAttr("data-lazy-src") -> attr("abs:data-lazy-src")
            hasAttr("srcset") -> attr("abs:srcset").substringBefore(" ")
            else -> attr("abs:src")
        }.ifBlank { null }
    }

    private companion object {
        val M3U8_REGEX = Regex("""https?://[^\s"'\\]+\.m3u8[^\s"'\\]*""")
        val WHITESPACE_REGEX = Regex("""\s+""")
    }
}
