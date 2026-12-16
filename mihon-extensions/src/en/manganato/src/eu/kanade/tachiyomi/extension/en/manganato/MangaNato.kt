package eu.kanade.tachiyomi.extension.en.manganato

import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.source.model.Filter
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.online.ParsedHttpSource
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Headers
import okhttp3.Request
import okhttp3.Response
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import uy.kohesive.injekt.injectLazy
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

class MangaNato : ParsedHttpSource() {

    override val name = "MangaNato - SugoiNull"

    override val baseUrl = "https://www.manganato.gg"

    override val lang = "en"

    override val supportsLatest = true

    private val json: Json by injectLazy()

    override fun headersBuilder(): Headers.Builder = super.headersBuilder()
        .add("Referer", "$baseUrl/")
        .add("Origin", baseUrl)
        .add("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36")

    // ============================== Popular ==============================

    override fun popularMangaRequest(page: Int): Request =
        GET("$baseUrl/manga-list/hot-manga?page=$page", headers)

    override fun popularMangaSelector() = "div.list-comic-item-wrap"

    override fun popularMangaFromElement(element: Element): SManga = SManga.create().apply {
        val link = element.selectFirst("h3 a, a.list-story-item, a[href*=/manga/]")!!
        setUrlWithoutDomain(link.attr("href"))
        title = link.attr("title").ifBlank { link.text().trim() }
        val img = element.selectFirst("img")
        thumbnail_url = img?.attr("data-src")?.ifBlank { img.attr("src") }?.trim()
    }

    override fun popularMangaNextPageSelector() =
        "div.panel_page_number div.group_page a.page_select + a[href], div.panel_page_number a.page_last[href]"

    // ============================== Latest ===============================

    override fun latestUpdatesRequest(page: Int): Request =
        GET("$baseUrl/manga-list/latest-manga?page=$page", headers)

    override fun latestUpdatesSelector() = popularMangaSelector()

    override fun latestUpdatesFromElement(element: Element) = popularMangaFromElement(element)

    override fun latestUpdatesNextPageSelector() = popularMangaNextPageSelector()

    // ============================== Search ===============================

    override fun searchMangaRequest(page: Int, query: String, filters: FilterList): Request {
        val q = query.trim()
        if (q.isNotBlank()) {
            val slug = q.lowercase(Locale.ROOT)
                .replace(Regex("[^a-z0-9]+"), "_")
                .trim('_')
            val url = if (page == 1) "$baseUrl/search/story/$slug" else "$baseUrl/search/story/$slug?page=$page"
            return GET(url, headers)
        }

        val genreFilter = filters.filterIsInstance<GenreFilter>().firstOrNull()
        val genreSlug = genreFilter?.selectedSlug().orEmpty()
        return if (genreSlug.isNotBlank()) {
            GET("$baseUrl/genre/$genreSlug?page=$page", headers)
        } else {
            popularMangaRequest(page)
        }
    }

    override fun searchMangaSelector() = "div.panel_story_list div.story_item, div.list-comic-item-wrap"

    override fun searchMangaFromElement(element: Element): SManga = SManga.create().apply {
        val link = element.selectFirst("h3.story_name a, h3 a, a[href*=/manga/]")!!
        setUrlWithoutDomain(link.attr("href"))
        title = link.attr("title").ifBlank { link.text().trim() }
        val img = element.selectFirst("img")
        thumbnail_url = img?.attr("data-src")?.ifBlank { img.attr("src") }?.trim()
    }

    override fun searchMangaNextPageSelector() = popularMangaNextPageSelector()

    // ============================== Details ==============================

    override fun mangaDetailsParse(document: Document): SManga = SManga.create().apply {
        title = document.selectFirst("ul.manga-info-text h1, h1")?.text()?.trim().orEmpty()
        val img = document.selectFirst("div.manga-info-pic img")
        thumbnail_url = img?.attr("data-src")?.ifBlank { img.attr("src") }?.trim()

        val infoItems = document.select("ul.manga-info-text li")
        for (li in infoItems) {
            val text = li.text()
            when {
                text.contains("Author", ignoreCase = true) -> {
                    author = li.select("a").eachText().joinToString().ifBlank {
                        text.substringAfter(":").trim()
                    }
                }
                text.contains("Status", ignoreCase = true) -> {
                    val st = text.substringAfter(":").trim()
                    status = when {
                        st.contains("Ongoing", ignoreCase = true) -> SManga.ONGOING
                        st.contains("Completed", ignoreCase = true) -> SManga.COMPLETED
                        else -> SManga.UNKNOWN
                    }
                }
                text.contains("Genres", ignoreCase = true) -> {
                    genre = li.select("a").eachText().joinToString()
                }
            }
        }

        description = document.selectFirst("div#contentBox, div#noidungm")?.ownText()?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: document.selectFirst("div#contentBox, div#noidungm")?.text()?.trim()
    }

    // ============================== Chapters =============================

    override fun chapterListRequest(manga: SManga): Request {
        val slug = manga.url.substringAfter("/manga/").substringBefore("/").substringBefore("?")
        val apiHeaders = headersBuilder()
            .set("Accept", "application/json")
            .set("Referer", "$baseUrl/manga/$slug")
            .build()
        return GET("$baseUrl/api/manga/$slug/chapters?limit=5000&offset=0", apiHeaders)
    }

    override fun chapterListParse(response: Response): List<SChapter> {
        val slug = response.request.url.toString()
            .substringAfter("/api/manga/")
            .substringBefore("/chapters")
        val body = response.body.string()
        val root = json.parseToJsonElement(body).jsonObject
        val chaptersArr = root["data"]?.jsonObject?.get("chapters")?.jsonArray ?: return emptyList()

        return chaptersArr.mapNotNull { el ->
            val obj = el.jsonObject
            val chSlug = obj["chapter_slug"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val chName = obj["chapter_name"]?.jsonPrimitive?.contentOrNull ?: chSlug
            val chNum = obj["chapter_num"]?.jsonPrimitive?.floatOrNull ?: -1f
            val updatedAt = obj["updated_at"]?.jsonPrimitive?.contentOrNull

            SChapter.create().apply {
                url = "/manga/$slug/$chSlug"
                name = chName
                if (chNum >= 0f) chapter_number = chNum
                date_upload = parseIsoDate(updatedAt)
            }
        }
    }

    override fun chapterListSelector() = throw UnsupportedOperationException("Not used")

    override fun chapterFromElement(element: Element) = throw UnsupportedOperationException("Not used")

    private fun parseIsoDate(raw: String?): Long {
        if (raw.isNullOrBlank()) return 0L
        return runCatching { ISO_DATE_FORMAT.parse(raw.substringBefore("."))?.time }.getOrNull() ?: 0L
    }

    // ============================== Pages ================================

    override fun pageListParse(document: Document): List<Page> {
        val domUrls = document.select("div.container-chapter-reader img").mapNotNull { img ->
            val raw = img.attr("data-src").ifBlank { img.attr("src") }.trim()
            raw.takeIf { it.startsWith("http") && !it.contains("loadingimg") }
        }
        if (domUrls.isNotEmpty()) {
            return domUrls.distinct().mapIndexed { idx, url -> Page(idx, "", url) }
        }

        // Fallback para arrays JS `var cdns = [...]` e `var chapterImages = [...]`
        val html = document.html()
        val cdn = CDN_REGEX.find(html)?.groupValues?.getOrNull(1)?.replace("\\/", "/")?.trimEnd('/')
            ?: return emptyList()
        val imagesRaw = IMAGES_REGEX.find(html)?.groupValues?.getOrNull(1) ?: return emptyList()
        val paths = QUOTED_REGEX.findAll(imagesRaw)
            .map { it.groupValues[1].replace("\\/", "/").trimStart('/') }
            .toList()

        return paths.mapIndexed { idx, path -> Page(idx, "", "$cdn/$path") }
    }

    override fun imageUrlParse(document: Document): String = throw UnsupportedOperationException("Not used")

    override fun imageRequest(page: Page): Request {
        val imgHeaders = headersBuilder()
            .set("Referer", "$baseUrl/")
            .build()
        return GET(page.imageUrl!!, imgHeaders)
    }

    // ============================== Filters ==============================

    override fun getFilterList() = FilterList(
        Filter.Header("Obs: filtros de gênero são usados quando a busca por texto está vazia."),
        GenreFilter(),
    )

    private class GenreFilter : Filter.Select<String>(
        "Genre",
        GENRES.map { it.first }.toTypedArray(),
    ) {
        fun selectedSlug(): String = GENRES[state].second
    }

    private companion object {
        val ISO_DATE_FORMAT = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val CDN_REGEX = Regex("""var\s+cdns\s*=\s*\[\s*"([^"]+)"""")
        val IMAGES_REGEX = Regex("""var\s+chapterImages\s*=\s*\[([^\]]+)]""")
        val QUOTED_REGEX = Regex(""""([^"]+)"""")

        val GENRES = listOf(
            "All" to "",
            "Action" to "action",
            "Adventure" to "adventure",
            "Comedy" to "comedy",
            "Drama" to "drama",
            "Fantasy" to "fantasy",
            "Horror" to "horror",
            "Isekai" to "isekai",
            "Martial Arts" to "martial-arts",
            "Mystery" to "mystery",
            "Romance" to "romance",
            "Sci-fi" to "sci-fi",
            "Seinen" to "seinen",
            "Shoujo" to "shoujo",
            "Shounen" to "shounen",
            "Slice of Life" to "slice-of-life",
            "Supernatural" to "supernatural",
            "Webtoons" to "webtoons",
        )
    }
}
