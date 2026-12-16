package eu.kanade.tachiyomi.extension.en.mangatown

import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.source.model.Filter
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.online.ParsedHttpSource
import okhttp3.Headers
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale

class MangaTown : ParsedHttpSource() {

    override val name = "MangaTown - SugoiNull"

    override val baseUrl = "https://www.mangatown.com"

    override val lang = "en"

    override val supportsLatest = true

    override val client: OkHttpClient by lazy {
        network.client.newBuilder()
            .addInterceptor(SimpleRateLimitInterceptor(minIntervalMs = 350L))
            .build()
    }

    override fun headersBuilder(): Headers.Builder = super.headersBuilder()
        .add("Referer", "$baseUrl/")
        .add("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36")

    // ============================== Popular ==============================

    override fun popularMangaRequest(page: Int): Request {
        val url = if (page == 1) "$baseUrl/hot/" else "$baseUrl/hot/$page.htm"
        return GET(url, headers)
    }

    override fun popularMangaSelector() = "ul.manga_pic_list li"

    override fun popularMangaFromElement(element: Element): SManga = SManga.create().apply {
        val link = element.selectFirst("p.title a, a.manga_cover")!!
        setUrlWithoutDomain(link.attr("href"))
        title = link.attr("title").ifBlank { link.text().trim() }
        thumbnail_url = element.selectFirst("img")?.attr("abs:src")?.upgradeHttp()
    }

    override fun popularMangaNextPageSelector() = "div.next-page a.next, a.next"

    // ============================== Latest ===============================

    override fun latestUpdatesRequest(page: Int): Request {
        val url = if (page == 1) "$baseUrl/latest/" else "$baseUrl/latest/$page.htm"
        return GET(url, headers)
    }

    override fun latestUpdatesSelector() = popularMangaSelector()

    override fun latestUpdatesFromElement(element: Element) = popularMangaFromElement(element)

    override fun latestUpdatesNextPageSelector() = popularMangaNextPageSelector()

    // ============================== Search ===============================

    override fun searchMangaRequest(page: Int, query: String, filters: FilterList): Request {
        val q = query.trim()
        if (q.isNotBlank()) {
            val encoded = URLEncoder.encode(q, "UTF-8")
            val url = if (page == 1) {
                "$baseUrl/search?name=$encoded"
            } else {
                "$baseUrl/search?name=$encoded&page=$page"
            }
            return GET(url, headers)
        }

        val genreSlug = filters.filterIsInstance<GenreFilter>().firstOrNull()?.selectedSlug().orEmpty()
        return if (genreSlug.isNotBlank()) {
            val url = if (page == 1) "$baseUrl/hot/$genreSlug/" else "$baseUrl/hot/$genreSlug/$page.htm"
            GET(url, headers)
        } else {
            popularMangaRequest(page)
        }
    }

    override fun searchMangaSelector() = "ul.manga_pic_list li"

    override fun searchMangaFromElement(element: Element) = popularMangaFromElement(element)

    override fun searchMangaNextPageSelector() = popularMangaNextPageSelector()

    // ============================== Details ==============================

    override fun mangaDetailsParse(document: Document): SManga = SManga.create().apply {
        title = document.selectFirst("h1.title-top")?.text()?.trim().orEmpty()
        thumbnail_url = document.selectFirst("div.detail_info img")?.attr("abs:src")?.upgradeHttp()

        val infoLis = document.select("div.detail_info ul li")
        for (li in infoLis) {
            val text = li.text()
            when {
                text.startsWith("Author", ignoreCase = true) -> {
                    author = li.select("a").eachText().joinToString()
                }
                text.startsWith("Artist", ignoreCase = true) -> {
                    artist = li.select("a").eachText().joinToString()
                }
                text.startsWith("Genre", ignoreCase = true) -> {
                    genre = li.select("a").eachText().joinToString()
                }
                text.startsWith("Status", ignoreCase = true) -> {
                    status = when {
                        text.contains("Ongoing", ignoreCase = true) -> SManga.ONGOING
                        text.contains("Completed", ignoreCase = true) -> SManga.COMPLETED
                        else -> SManga.UNKNOWN
                    }
                }
            }
        }

        val summary = document.selectFirst("span#show")?.ownText()?.trim()
            ?: document.selectFirst("span#show")?.text()?.trim()
        val licensed = document.selectFirst("div.chapter_content")?.text()?.contains("has been licensed", ignoreCase = true) == true
        description = buildString {
            if (licensed) append("[Licensed / indisponível no site]\n\n")
            if (!summary.isNullOrBlank()) append(summary)
        }.trim()
    }

    // ============================== Chapters =============================

    override fun chapterListSelector() = "ul.chapter_list li"

    override fun chapterFromElement(element: Element): SChapter = SChapter.create().apply {
        val link = element.selectFirst("a[href]")!!
        setUrlWithoutDomain(link.attr("href"))
        val extra = element.select("span:not(.time)").eachText().joinToString(" ").trim()
        val baseTitle = link.text().trim()
        name = if (extra.isNotBlank() && !baseTitle.contains(extra)) "$baseTitle - $extra" else baseTitle
        val dateText = element.selectFirst("span.time")?.text()?.trim().orEmpty()
        date_upload = parseDate(dateText)
    }

    private fun parseDate(raw: String): Long {
        if (raw.isBlank()) return 0L
        return runCatching { DATE_FORMAT.parse(raw)?.time }.getOrNull() ?: 0L
    }

    // ============================== Pages ================================

    override fun pageListParse(document: Document): List<Page> {
        val options = document.select("div.page_select select option[value]")
            .map { it.attr("value").trim() }
            .filter { it.isNotBlank() && !it.contains("featured.html", ignoreCase = true) }
            .distinct()

        return options.mapIndexed { idx, path ->
            val fullUrl = when {
                path.startsWith("http://") || path.startsWith("https://") -> path
                path.startsWith("//") -> "https:$path"
                path.startsWith("/") -> "$baseUrl$path"
                else -> "$baseUrl/$path"
            }
            Page(idx, fullUrl)
        }
    }

    override fun imageUrlParse(document: Document): String {
        val img = document.selectFirst("img#image, img.image")
            ?: throw Exception("Imagem da página não encontrada (capítulo pode estar licenciado ou 404)")
        val src = img.attr("src").trim()
        return when {
            src.startsWith("http://") || src.startsWith("https://") -> src
            src.startsWith("//") -> "https:$src"
            else -> "$baseUrl/${src.trimStart('/')}"
        }
    }

    override fun imageRequest(page: Page): Request {
        val referer = page.url.ifBlank { "$baseUrl/" }
        val imgHeaders = headersBuilder()
            .set("Referer", referer)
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

    private class SimpleRateLimitInterceptor(private val minIntervalMs: Long) : Interceptor {
        private var lastRequestAt = 0L

        override fun intercept(chain: Interceptor.Chain): okhttp3.Response {
            synchronized(this) {
                val now = System.currentTimeMillis()
                val wait = minIntervalMs - (now - lastRequestAt)
                if (wait > 0) Thread.sleep(wait)
                lastRequestAt = System.currentTimeMillis()
            }
            return chain.proceed(chain.request())
        }
    }

    private fun String.upgradeHttp(): String = when {
        startsWith("//") -> "https:$this"
        startsWith("http://") -> replaceFirst("http://", "https://")
        else -> this
    }

    private companion object {
        val DATE_FORMAT = SimpleDateFormat("MMM d,yyyy", Locale.US)

        val GENRES = listOf(
            "All" to "",
            "Action" to "action",
            "Adventure" to "adventure",
            "Comedy" to "comedy",
            "Drama" to "drama",
            "Fantasy" to "fantasy",
            "Horror" to "horror",
            "Mystery" to "mystery",
            "Romance" to "romance",
            "Sci-fi" to "sci_fi",
            "Seinen" to "seinen",
            "Shoujo" to "shoujo",
            "Shounen" to "shounen",
            "Slice of Life" to "slice_of_life",
            "Supernatural" to "supernatural",
        )
    }
}
