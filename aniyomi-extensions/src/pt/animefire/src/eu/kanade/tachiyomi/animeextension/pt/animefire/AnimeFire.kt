package eu.kanade.tachiyomi.animeextension.pt.animefire

import android.app.Application
import android.content.SharedPreferences
import androidx.preference.ListPreference
import androidx.preference.PreferenceScreen
import eu.kanade.tachiyomi.animesource.ConfigurableAnimeSource
import eu.kanade.tachiyomi.animesource.model.AnimeFilter
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.AnimesPage
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.lib.playlistutils.PlaylistUtils
import eu.kanade.tachiyomi.network.GET
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Headers
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import okhttp3.Response
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import uy.kohesive.injekt.injectLazy
import java.net.URLEncoder
import java.util.Locale

class AnimeFire : AnimeHttpSource(), ConfigurableAnimeSource {

    override val name = "Anime Fire - SugoiNull"

    override val baseUrl = "https://animefire.one"

    override val lang = "pt-BR"

    override val supportsLatest = true

    private val apiUrl = "https://api.animefire.one"

    private val json: Json by injectLazy()

    private val playlistUtils by lazy { PlaylistUtils(client, headers) }

    private val preferences: SharedPreferences by lazy {
        Injekt.get<Application>().getSharedPreferences("source_$id", 0)
    }

    override fun headersBuilder(): Headers.Builder {
        return super.headersBuilder()
            .add("Referer", "$baseUrl/")
            .add("Origin", baseUrl)
            .add("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36")
    }

    // ============================== Popular Anime ==============================

    override fun popularAnimeRequest(page: Int): Request {
        return GET("$apiUrl/animes?page=$page", headers)
    }

    override fun popularAnimeParse(response: Response): AnimesPage {
        return parseAnimeListing(response)
    }

    // ============================== Latest Updates ==============================

    override fun latestUpdatesRequest(page: Int): Request {
        return if (page == 1) {
            GET("$apiUrl/animes/lancamentos", headers)
        } else {
            GET("$apiUrl/animes?page=$page", headers)
        }
    }

    override fun latestUpdatesParse(response: Response): AnimesPage {
        return parseAnimeListing(response)
    }

    // ============================== Search Anime ==============================

    override fun searchAnimeRequest(page: Int, query: String, filters: AnimeFilterList): Request {
        val q = query.trim()
        if (q.startsWith(PREFIX_SEARCH)) {
            val id = q.removePrefix(PREFIX_SEARCH).trim()
            return GET("$apiUrl/anime/$id", headers)
        }

        var genre = ""
        var audio = ""
        for (filter in filters) {
            when (filter) {
                is GenreFilter -> genre = filter.selected()
                is AudioFilter -> audio = filter.selected()
                else -> {}
            }
        }

        val urlBuilder = if (q.isNotEmpty()) {
            "$apiUrl/animes/pesquisar".toHttpUrl().newBuilder()
                .addQueryParameter("q", q)
        } else {
            "$apiUrl/animes".toHttpUrl().newBuilder()
        }

        urlBuilder.addQueryParameter("page", page.toString())
        if (genre.isNotEmpty()) {
            urlBuilder.addQueryParameter("genre", genre)
        }
        if (audio.isNotEmpty()) {
            urlBuilder.addQueryParameter("audio", audio)
        }

        return GET(urlBuilder.build().toString(), headers)
    }

    override fun searchAnimeParse(response: Response): AnimesPage {
        val jsonStr = response.body.string()
        val parsed = json.parseToJsonElement(jsonStr).jsonObject
        val dataObj = parsed["data"]
        if (dataObj is JsonObject && dataObj.containsKey("hero")) {
            val hero = dataObj["hero"]!!.jsonObject
            val id = hero["id"]!!.jsonPrimitive.content
            val anime = SAnime.create().apply {
                title = extractTitle(hero) ?: id
                url = "/anime/$id"
                thumbnail_url = extractPoster(hero)
                initialized = false
            }
            return AnimesPage(listOf(anime), false)
        }
        return parseAnimeListingJson(parsed)
    }

    // ============================== Anime Details ==============================

    override fun animeDetailsRequest(anime: SAnime): Request {
        val id = getAnimeId(anime.url)
        return GET("$apiUrl/anime/$id", headers)
    }

    override fun animeDetailsParse(response: Response): SAnime {
        val jsonStr = response.body.string()
        val parsed = json.parseToJsonElement(jsonStr).jsonObject
        val data = parsed["data"]?.jsonObject ?: return SAnime.create()
        val hero = data["hero"]?.jsonObject ?: return SAnime.create()

        return SAnime.create().apply {
            val titles = hero["titles"]?.jsonObject
            title = extractTitle(hero) ?: hero["id"]?.jsonPrimitive?.contentOrNull.orEmpty()
            thumbnail_url = extractPoster(hero)

            val genresList = hero["genres"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList()
            genre = genresList.joinToString(", ")

            status = parseStatus(hero["status"]?.jsonPrimitive?.contentOrNull)

            val sb = StringBuilder()
            hero["synopsis"]?.jsonPrimitive?.contentOrNull?.let {
                sb.append(it).append("\n\n")
            }
            titles?.get("JP")?.jsonPrimitive?.contentOrNull?.let {
                sb.append("Título japonês: ").append(it).append("\n")
            }
            hero["audio"]?.jsonPrimitive?.contentOrNull?.let {
                sb.append("Áudio: ").append(it).append("\n")
            }
            hero["age_rating"]?.jsonPrimitive?.contentOrNull?.let {
                sb.append("Classificação: ").append(it).append("\n")
            }
            hero["score"]?.jsonPrimitive?.contentOrNull?.let {
                sb.append("Nota: ").append(it).append("\n")
            }
            description = sb.toString().trim()
            initialized = true
        }
    }

    // ============================== Episodes ==============================

    override fun episodeListRequest(anime: SAnime): Request {
        val id = getAnimeId(anime.url)
        return GET("$apiUrl/anime/$id", headers)
    }

    override fun episodeListParse(response: Response): List<SEpisode> {
        val jsonStr = response.body.string()
        val parsed = json.parseToJsonElement(jsonStr).jsonObject
        val data = parsed["data"]?.jsonObject ?: return emptyList()
        val episodesArray = data["episodes"]?.jsonArray ?: return emptyList()

        val seasonsArray = data["seasons"]?.jsonArray
        val seasonCount = seasonsArray?.size ?: 1

        val seasonFirstEpMap = mutableMapOf<Int, Int>()
        seasonsArray?.forEach { sElement ->
            val s = sElement.jsonObject
            val num = s["number"]?.jsonPrimitive?.intOrNull ?: return@forEach
            val firstEp = s["first_episode_number"]?.jsonPrimitive?.intOrNull
            if (firstEp != null) {
                seasonFirstEpMap[num] = firstEp
            }
        }

        val episodes = episodesArray.mapNotNull { epElement ->
            val ep = epElement.jsonObject
            val id = ep["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val number = ep["number"]?.jsonPrimitive?.intOrNull ?: 1
            val season = ep["season"]?.jsonPrimitive?.intOrNull ?: 1
            val epTitle = ep["title"]?.jsonPrimitive?.contentOrNull

            SEpisode.create().apply {
                url = "/episode/$id"

                name = when {
                    seasonCount > 1 && !epTitle.isNullOrBlank() -> "T$season : Ep. $number - $epTitle"
                    seasonCount > 1 -> "T$season : Episódio $number"
                    !epTitle.isNullOrBlank() -> "Ep. $number - $epTitle"
                    data["format"]?.jsonPrimitive?.contentOrNull == "movie" -> "Filme"
                    else -> "Episódio $number"
                }

                val firstEpNumber = seasonFirstEpMap[season]
                episode_number = if (firstEpNumber != null) {
                    (firstEpNumber + number - 1).toFloat()
                } else if (seasonCount > 1) {
                    (season * 1000 + number).toFloat()
                } else {
                    number.toFloat()
                }
            }
        }

        return episodes.reversed()
    }

    // ============================== Video Urls ==============================

    override fun videoListRequest(episode: SEpisode): Request {
        val id = episode.url.removePrefix("/episode/").substringBefore("/").substringBefore("?")
        return GET("$apiUrl/episode/$id", headers)
    }

    override fun videoListParse(response: Response): List<Video> {
        val jsonStr = response.body.string()
        val parsed = json.parseToJsonElement(jsonStr).jsonObject
        val data = parsed["data"]?.jsonObject ?: return emptyList()
        val streams = data["streams"]?.jsonArray ?: return emptyList()

        val videoList = mutableListOf<Video>()
        val streamHeaders = headersBuilder()
            .set("Referer", "$baseUrl/")
            .set("Origin", baseUrl)
            .build()

        for (streamElement in streams) {
            val stream = streamElement.jsonObject
            val isOffline = stream["is_offline"]?.jsonPrimitive?.booleanOrNull == true
            if (isOffline) continue

            val audio = stream["audio"]?.jsonPrimitive?.contentOrNull ?: "Principal"
            val streamUrl = stream["url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: continue
            val qualities = stream["qualities"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList()
            val qualityStr = if (qualities.isNotEmpty()) " (${qualities.joinToString(", ")})" else ""
            val audioTitle = audio.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }

            val extracted = runCatching {
                playlistUtils.extractFromHls(
                    playlistUrl = streamUrl,
                    referer = "$baseUrl/",
                    masterHeaders = streamHeaders,
                    videoHeaders = streamHeaders,
                    videoNameGen = { quality -> "$audioTitle - $quality" },
                ).map { video ->
                    val targetUrl = video.videoUrl ?: video.url
                    val hlsUrl = appendM3u8Hint(targetUrl)
                    Video(
                        url = "$hlsUrl#$audio",
                        quality = video.quality,
                        videoUrl = hlsUrl,
                        headers = streamHeaders,
                        subtitleTracks = video.subtitleTracks,
                        audioTracks = video.audioTracks,
                    )
                }
            }.getOrDefault(emptyList())

            if (extracted.isNotEmpty()) {
                videoList.addAll(extracted)
            } else {
                val hlsUrl = appendM3u8Hint(streamUrl)
                videoList.add(
                    Video(
                        url = "$hlsUrl#$audio",
                        quality = "$audioTitle - HLS$qualityStr",
                        videoUrl = hlsUrl,
                        headers = streamHeaders,
                    ),
                )
            }
        }

        return sortVideos(videoList.distinctBy { it.url })
    }

    private fun appendM3u8Hint(url: String): String {
        if (url.contains(".m3u8", ignoreCase = true)) return url
        return if (url.contains("?")) "$url&.m3u8" else "$url?.m3u8"
    }

    // ============================== Filters ==============================

    override fun getFilterList(): AnimeFilterList {
        return AnimeFilterList(
            GenreFilter(),
            AudioFilter(),
        )
    }

    class GenreFilter : AnimeFilter.Select<String>("Gênero", GENRES) {
        fun selected(): String = if (state == 0) "" else GENRES[state]
    }

    class AudioFilter : AnimeFilter.Select<String>("Áudio", AUDIOS) {
        fun selected(): String = when (state) {
            1 -> "dublado"
            2 -> "legendado"
            else -> ""
        }
    }

    // ============================== Preferences ==============================

    override fun setupPreferenceScreen(screen: PreferenceScreen) {
        ListPreference(screen.context).apply {
            key = PREF_AUDIO_KEY
            title = "Áudio preferido"
            entries = arrayOf("Sem preferência", "Dublado", "Legendado")
            entryValues = arrayOf("none", "dublado", "legendado")
            setDefaultValue(PREF_AUDIO_DEFAULT)
            summary = "%s"
            setOnPreferenceChangeListener { _, newValue ->
                preferences.edit().putString(key, newValue as String).commit()
            }
        }.also(screen::addPreference)
    }

    private fun sortVideos(list: List<Video>): List<Video> {
        val prefAudio = preferences.getString(PREF_AUDIO_KEY, PREF_AUDIO_DEFAULT) ?: PREF_AUDIO_DEFAULT
        if (prefAudio == "none") return list
        return list.sortedWith(
            compareByDescending<Video> { video ->
                video.quality.contains(prefAudio, ignoreCase = true)
            },
        )
    }

    // ============================== Helpers ==============================

    private fun parseAnimeListing(response: Response): AnimesPage {
        val jsonStr = response.body.string()
        val parsed = json.parseToJsonElement(jsonStr).jsonObject
        return parseAnimeListingJson(parsed)
    }

    private fun parseAnimeListingJson(parsed: JsonObject): AnimesPage {
        val dataElement = parsed["data"] ?: return AnimesPage(emptyList(), false)
        val dataArray = when (dataElement) {
            is JsonArray -> dataElement
            is JsonObject -> dataElement["animes"]?.jsonArray ?: return AnimesPage(emptyList(), false)
            else -> return AnimesPage(emptyList(), false)
        }

        val animeList = dataArray.mapNotNull { itemElement ->
            val item = itemElement.jsonObject
            val id = item["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val title = extractTitle(item) ?: return@mapNotNull null
            val thumb = extractPoster(item)

            SAnime.create().apply {
                this.title = title
                url = "/anime/$id"
                thumbnail_url = thumb
            }
        }

        val meta = parsed["meta"]?.jsonObject
        val hasNextPage = if (meta != null) {
            val currentPage = meta["current_page"]?.jsonPrimitive?.intOrNull ?: 1
            val lastPage = meta["last_page"]?.jsonPrimitive?.intOrNull ?: 1
            currentPage < lastPage
        } else {
            dataElement is JsonObject && animeList.isNotEmpty()
        }

        return AnimesPage(animeList, hasNextPage)
    }

    private fun extractTitle(item: JsonObject): String? {
        val titles = item["titles"] as? JsonObject
        return titles?.get("BR")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: titles?.get("JP")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: titles?.get("US")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: item["title"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: item["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
    }

    private fun extractPoster(item: JsonObject): String? {
        val direct = item["poster_src"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") }
        if (direct != null) return direct
        val srcset = item["poster_srcset"]?.jsonPrimitive?.contentOrNull ?: return null
        return srcset.split(",")
            .firstOrNull()
            ?.trim()
            ?.substringBefore(" ")
            ?.takeIf { it.startsWith("http") }
    }

    private fun parseStatus(status: String?): Int {
        return when (status?.lowercase(Locale.ROOT)?.trim()) {
            "airing" -> SAnime.ONGOING
            "completed" -> SAnime.COMPLETED
            else -> SAnime.UNKNOWN
        }
    }

    private fun getAnimeId(url: String): String {
        val clean = url.removePrefix("/anime/").removePrefix("/animes/").substringBefore("/").substringBefore("?")
        val isLegacySlug = clean.endsWith("-todos-os-episodios") || (clean.length > 14 && clean.contains("-"))
        if (isLegacySlug) {
            try {
                val query = clean.removeSuffix("-todos-os-episodios").replace("-", " ")
                val searchUrl = "$apiUrl/animes/pesquisar?q=${URLEncoder.encode(query, "UTF-8")}"
                val res = client.newCall(GET(searchUrl, headers)).execute()
                if (res.isSuccessful) {
                    val body = res.body.string()
                    val parsed = json.parseToJsonElement(body).jsonObject
                    val data = parsed["data"]?.jsonArray
                    val first = data?.firstOrNull()?.jsonObject
                    val id = first?.get("id")?.jsonPrimitive?.contentOrNull
                    if (!id.isNullOrBlank()) return id
                }
            } catch (_: Exception) {
                // Ignore and fall back to clean ID
            }
        }
        return clean
    }

    companion object {
        const val PREFIX_SEARCH = "id:"
        private const val PREF_AUDIO_KEY = "preferred_audio"
        private const val PREF_AUDIO_DEFAULT = "none"

        private val GENRES = arrayOf(
            "Todos",
            "Ação",
            "Aventura",
            "Comédia",
            "Drama",
            "Ecchi",
            "Esporte",
            "Fantasia",
            "Ficção científica",
            "Harém",
            "Isekai",
            "Mecha",
            "Mistério",
            "Musical",
            "Romance",
            "Seinen",
            "Shoujo",
            "Shounen",
            "Slice of life",
            "Sobrenatural",
            "Suspense",
            "Terror",
            "Vida escolar",
            "Yaoi",
            "Yuri",
        )

        private val AUDIOS = arrayOf(
            "Todos",
            "Dublado",
            "Legendado",
        )
    }
}
