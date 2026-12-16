package eu.kanade.tachiyomi.extension.en.fanfox

import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.online.ParsedHttpSource
import okhttp3.Headers
import okhttp3.Request
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale

class FanFox : ParsedHttpSource() {

    override val name = "FanFox - SugoiNull"

    override val baseUrl = "https://fanfox.net"

    override val lang = "en"

    override val supportsLatest = true

    private val mobileUrl = "https://m.fanfox.net"

    override fun headersBuilder(): Headers.Builder = super.headersBuilder()
        .add("Referer", "$baseUrl/")
        .add("Cookie", "isAdult=1")
        .add("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36")

    // ============================== Popular ==============================

    override fun popularMangaRequest(page: Int): Request {
        val url = if (page == 1) "$baseUrl/directory/" else "$baseUrl/directory/$page.html"
        return GET(url, headers)
    }

    override fun popularMangaSelector() = "ul.manga-list-1-list li"

    override fun popularMangaFromElement(element: Element): SManga = SManga.create().apply {
        val link = element.selectFirst("p.manga-list-1-item-title a, a[href*=/manga/]")!!
        setUrlWithoutDomain(link.attr("href"))
        title = link.attr("title").ifBlank { link.text().trim() }
        thumbnail_url = element.selectFirst("img")?.attr("abs:src")?.upgradeHttp()
    }

    override fun popularMangaNextPageSelector() = "div.pager-list-left a[href]:contains(>)"

    // ============================== Latest ===============================

    override fun latestUpdatesRequest(page: Int): Request {
        val url = if (page == 1) "$baseUrl/releases/" else "$baseUrl/releases/$page.html"
        return GET(url, headers)
    }

    override fun latestUpdatesSelector() = "ul.manga-list-4-list > li, ul.manga-list-1-list li"

    override fun latestUpdatesFromElement(element: Element): SManga = SManga.create().apply {
        val link = element.selectFirst("p.manga-list-4-item-title a, p.manga-list-1-item-title a, a[href*=/manga/]")!!
        setUrlWithoutDomain(link.attr("href"))
        title = link.attr("title").ifBlank { link.text().trim() }
        thumbnail_url = element.selectFirst("img")?.attr("abs:src")?.upgradeHttp()
    }

    override fun latestUpdatesNextPageSelector() = popularMangaNextPageSelector()

    // ============================== Search ===============================

    override fun searchMangaRequest(page: Int, query: String, filters: FilterList): Request {
        val q = query.trim()
        if (q.isBlank()) return popularMangaRequest(page)
        val encoded = URLEncoder.encode(q, "UTF-8")
        return GET("$baseUrl/search?title=$encoded&page=$page", headers)
    }

    override fun searchMangaSelector() = "ul.manga-list-4-list > li"

    override fun searchMangaFromElement(element: Element): SManga = latestUpdatesFromElement(element)

    override fun searchMangaNextPageSelector() = popularMangaNextPageSelector()

    // ============================== Details ==============================

    override fun mangaDetailsParse(document: Document): SManga = SManga.create().apply {
        title = document.selectFirst("span.detail-info-right-title-font")?.text()?.trim().orEmpty()
        thumbnail_url = document.selectFirst("img.detail-info-cover-img")?.attr("abs:src")?.upgradeHttp()
        author = document.select("p.detail-info-right-say a").eachText().joinToString()
        genre = document.select("p.detail-info-right-tag-list a").eachText().joinToString()
        description = document.selectFirst("p.fullcontent")?.text()?.trim()
            ?: document.selectFirst("p.detail-info-right-content")?.text()?.trim()
        val statusText = document.selectFirst("span.detail-info-right-title-tip")?.text()?.trim().orEmpty()
        status = when {
            statusText.contains("Ongoing", ignoreCase = true) -> SManga.ONGOING
            statusText.contains("Completed", ignoreCase = true) -> SManga.COMPLETED
            else -> SManga.UNKNOWN
        }
    }

    // ============================== Chapters =============================

    override fun chapterListSelector() = "div#chapterlist ul.detail-main-list li a[href]"

    override fun chapterFromElement(element: Element): SChapter = SChapter.create().apply {
        setUrlWithoutDomain(element.attr("href"))
        name = element.selectFirst("p.title3")?.text()?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: element.attr("title").ifBlank { element.text().trim() }
        val dateText = element.selectFirst("p.title2")?.text()?.trim().orEmpty()
        date_upload = parseDate(dateText)
    }

    private fun parseDate(raw: String): Long {
        if (raw.isBlank()) return 0L
        return runCatching { DATE_FORMAT.parse(raw)?.time }.getOrNull() ?: 0L
    }

    // ============================== Pages ================================

    override fun pageListRequest(chapter: SChapter): Request {
        val cleanPath = chapter.url.removePrefix("/manga/").removePrefix("/")
        val rollUrl = "$mobileUrl/roll_manga/$cleanPath"
        val rollHeaders = headersBuilder()
            .set("Referer", "$mobileUrl/")
            .build()
        return GET(rollUrl, rollHeaders)
    }

    override fun pageListParse(document: Document): List<Page> {
        val imgElements = document.select("div#viewer img")
            .ifEmpty { document.select("img[data-original]") }

        val urls = imgElements.mapNotNull { img ->
            val raw = img.attr("data-original").ifBlank { img.attr("src") }.trim()
            if (raw.isBlank() || raw.contains("/cover") || raw.contains("loading")) {
                null
            } else {
                when {
                    raw.startsWith("http://") || raw.startsWith("https://") -> raw
                    raw.startsWith("//") -> "https:$raw"
                    else -> "$mobileUrl/${raw.trimStart('/')}"
                }
            }
        }.distinct()

        return urls.mapIndexed { idx, imgUrl -> Page(idx, "", imgUrl) }
    }

    override fun imageUrlParse(document: Document): String = throw UnsupportedOperationException("Not used")

    override fun imageRequest(page: Page): Request {
        val imgHeaders = headersBuilder()
            .set("Referer", "$mobileUrl/")
            .build()
        return GET(page.imageUrl!!, imgHeaders)
    }

    private fun String.upgradeHttp(): String = when {
        startsWith("//") -> "https:$this"
        startsWith("http://") -> replaceFirst("http://", "https://")
        else -> this
    }

    private companion object {
        val DATE_FORMAT = SimpleDateFormat("MMM d,yyyy", Locale.US)
    }
}
