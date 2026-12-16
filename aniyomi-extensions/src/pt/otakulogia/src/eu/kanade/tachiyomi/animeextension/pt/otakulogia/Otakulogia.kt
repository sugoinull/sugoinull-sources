package eu.kanade.tachiyomi.animeextension.pt.otakulogia

import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.AnimesPage
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.network.POST
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Headers
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import uy.kohesive.injekt.injectLazy
import java.net.URLEncoder

class Otakulogia : AnimeHttpSource() {

    override val name = "Otakulogia - SugoiNull"

    override val baseUrl = "https://otakulogia.com"

    override val lang = "pt-BR"

    override val supportsLatest = true

    private val json: Json by injectLazy()

    private val apiUrl = "https://api.otakulogia.com/graphql"

    override fun headersBuilder(): Headers.Builder {
        return super.headersBuilder()
            .add("Referer", "$baseUrl/")
            .add("Origin", baseUrl)
            .add("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36")
    }

    private fun gqlRequest(query: String, variablesJsonStr: String = "{}"): Request {
        val payload = """{"query": "$query", "variables": $variablesJsonStr}"""
        val body = payload.toRequestBody("application/json; charset=utf-8".toMediaType())
        return POST(apiUrl, headers, body)
    }

    // ============================== Popular Anime ==============================
    override fun popularAnimeRequest(page: Int): Request {
        val offset = (page - 1) * 20
        val query = """query { latestReleases(input: { offset: $offset, limit: 20 }) { total items { id upstreamCid name slug posterUrl synopsis year status } } }"""
            .replace("\n", " ").replace(Regex("\\s+"), " ")
        return gqlRequest(query)
    }

    override fun popularAnimeParse(response: Response): AnimesPage {
        val jsonStr = response.body.string()
        val parsed = json.parseToJsonElement(jsonStr).jsonObject
        val data = parsed["data"]?.jsonObject ?: return AnimesPage(emptyList(), false)
        val latest = data["latestReleases"]?.jsonObject ?: return AnimesPage(emptyList(), false)
        val items = latest["items"]?.jsonArray ?: return AnimesPage(emptyList(), false)

        val animeList = items.mapNotNull { itemElement ->
            val item = itemElement.jsonObject
            val slug = item["slug"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val cid = item["upstreamCid"]?.jsonPrimitive?.intOrNull ?: 0
            SAnime.create().apply {
                url = "/anime/$slug?cid=$cid"
                title = item["name"]?.jsonPrimitive?.contentOrNull ?: slug
                thumbnail_url = item["posterUrl"]?.jsonPrimitive?.contentOrNull
            }
        }

        val hasNextPage = animeList.size >= 20
        return AnimesPage(animeList, hasNextPage)
    }

    // ============================== Latest Updates ==============================
    override fun latestUpdatesRequest(page: Int): Request = popularAnimeRequest(page)

    override fun latestUpdatesParse(response: Response): AnimesPage = popularAnimeParse(response)

    // ============================== Search Anime ==============================
    override fun searchAnimeRequest(page: Int, query: String, filters: AnimeFilterList): Request {
        val q = query.trim()
        if (q.isBlank()) return popularAnimeRequest(page)
        val queryGql = """query SearchAnimes(${'$'}input: SearchAnimesInput) { searchAnimes(input: ${'$'}input) { total items { id upstreamCid name slug posterUrl synopsis year status } } }"""
            .replace("\n", " ").replace(Regex("\\s+"), " ")
        val escapedQ = q.replace("\\", "\\\\").replace("\"", "\\\"")
        val variables = """{"input": {"query": "$escapedQ"}}"""
        return gqlRequest(queryGql, variables)
    }

    override fun searchAnimeParse(response: Response): AnimesPage {
        val jsonStr = response.body.string()
        val parsed = json.parseToJsonElement(jsonStr).jsonObject
        val data = parsed["data"]?.jsonObject ?: return AnimesPage(emptyList(), false)
        val search = data["searchAnimes"]?.jsonObject ?: data["latestReleases"]?.jsonObject ?: return AnimesPage(emptyList(), false)
        val items = search["items"]?.jsonArray ?: return AnimesPage(emptyList(), false)

        val animeList = items.mapNotNull { itemElement ->
            val item = itemElement.jsonObject
            val slug = item["slug"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val cid = item["upstreamCid"]?.jsonPrimitive?.intOrNull ?: 0
            SAnime.create().apply {
                url = "/anime/$slug?cid=$cid"
                title = item["name"]?.jsonPrimitive?.contentOrNull ?: slug
                thumbnail_url = item["posterUrl"]?.jsonPrimitive?.contentOrNull
            }
        }

        return AnimesPage(animeList, false)
    }

    // ============================== Anime Details ==============================
    override fun animeDetailsRequest(anime: SAnime): Request {
        val slug = anime.url.removePrefix("/anime/").substringBefore("?").trim('/')
        val query = """query AnimeBySlug(${'$'}slug: String!) { animeBySlug(slug: ${'$'}slug) { id upstreamCid name slug year status synopsis posterUrl } }"""
            .replace("\n", " ").replace(Regex("\\s+"), " ")
        val variables = """{"slug": "$slug"}"""
        return gqlRequest(query, variables)
    }

    override fun animeDetailsParse(response: Response): SAnime {
        val jsonStr = response.body.string()
        val parsed = json.parseToJsonElement(jsonStr).jsonObject
        val data = parsed["data"]?.jsonObject
        val anime = data?.get("animeBySlug")?.jsonObject ?: return SAnime.create()

        return SAnime.create().apply {
            title = anime["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
            thumbnail_url = anime["posterUrl"]?.jsonPrimitive?.contentOrNull
            description = anime["synopsis"]?.jsonPrimitive?.contentOrNull
            status = parseStatus(anime["status"]?.jsonPrimitive?.contentOrNull)
            initialized = true
        }
    }

    private fun parseStatus(status: String?): Int {
        return when (status?.lowercase()) {
            "em andamento", "airing" -> SAnime.ONGOING
            "concluído", "completed" -> SAnime.COMPLETED
            else -> SAnime.UNKNOWN
        }
    }

    // ============================== Episodes ==============================
    override fun episodeListRequest(anime: SAnime): Request {
        val cidStr = if (anime.url.contains("cid=")) {
            anime.url.substringAfter("cid=").substringBefore("&")
        } else {
            ""
        }
        val cid = cidStr.toIntOrNull()
        if (cid != null && cid > 0) {
            val query = """query AnimeCatalogDetail(${'$'}upstreamCid: Int!) { animeCatalogDetail(upstreamCid: ${'$'}upstreamCid) { episodes { id title episodeNumber videoUrl videoUrlFhd videoUrlSd } } }"""
                .replace("\n", " ").replace(Regex("\\s+"), " ")
            return gqlRequest(query, """{"upstreamCid": $cid}""")
        }

        val slug = anime.url.removePrefix("/anime/").substringBefore("?").trim('/')
        val querySlug = """query AnimeBySlug(${'$'}slug: String!) { animeBySlug(slug: ${'$'}slug) { upstreamCid } }"""
            .replace("\n", " ").replace(Regex("\\s+"), " ")
        val slugResp = client.newCall(gqlRequest(querySlug, """{"slug": "$slug"}""")).execute()
        val slugJson = json.parseToJsonElement(slugResp.body.string()).jsonObject
        val upstreamCid = slugJson["data"]?.jsonObject?.get("animeBySlug")?.jsonObject?.get("upstreamCid")?.jsonPrimitive?.intOrNull ?: 0

        val query = """query AnimeCatalogDetail(${'$'}upstreamCid: Int!) { animeCatalogDetail(upstreamCid: ${'$'}upstreamCid) { episodes { id title episodeNumber videoUrl videoUrlFhd videoUrlSd } } }"""
            .replace("\n", " ").replace(Regex("\\s+"), " ")
        return gqlRequest(query, """{"upstreamCid": $upstreamCid}""")
    }

    override fun episodeListParse(response: Response): List<SEpisode> {
        val jsonStr = response.body.string()
        val parsed = json.parseToJsonElement(jsonStr).jsonObject
        val data = parsed["data"]?.jsonObject ?: return emptyList()
        val catalog = data["animeCatalogDetail"]?.jsonObject ?: return emptyList()
        val epArray = catalog["episodes"]?.jsonArray ?: return emptyList()

        return epArray.mapNotNull { epElement ->
            val ep = epElement.jsonObject
            val id = ep["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val title = ep["title"]?.jsonPrimitive?.contentOrNull ?: "Episódio"
            val epNum = ep["episodeNumber"]?.jsonPrimitive?.floatOrNull ?: 1f
            val videoUrl = ep["videoUrl"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val videoUrlFhd = ep["videoUrlFhd"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val videoUrlSd = ep["videoUrlSd"]?.jsonPrimitive?.contentOrNull.orEmpty()

            SEpisode.create().apply {
                name = title
                episode_number = epNum
                url = "/episode/$id?videoUrl=${URLEncoder.encode(videoUrl, "UTF-8")}&fhd=${URLEncoder.encode(videoUrlFhd, "UTF-8")}&sd=${URLEncoder.encode(videoUrlSd, "UTF-8")}"
            }
        }.reversed()
    }

    // ============================== Video Urls ==============================
    override suspend fun getVideoList(episode: SEpisode): List<Video> {
        val fullUrl = if (episode.url.startsWith("http")) episode.url else "$baseUrl${episode.url}"
        return parseVideosFromUrl(fullUrl)
    }

    override fun videoListParse(response: Response): List<Video> {
        return parseVideosFromUrl(response.request.url.toString())
    }

    private fun parseVideosFromUrl(rawUrl: String): List<Video> {
        val httpUrl = rawUrl.toHttpUrlOrNull() ?: return emptyList()
        val videoList = mutableListOf<Video>()
        val streamHeaders = headersBuilder().set("Referer", "$baseUrl/").build()

        val fhd = httpUrl.queryParameter("fhd")?.takeIf { it.isNotBlank() && it != "null" }
        val hd = httpUrl.queryParameter("videoUrl")?.takeIf { it.isNotBlank() && it != "null" }
        val sd = httpUrl.queryParameter("sd")?.takeIf { it.isNotBlank() && it != "null" }

        if (fhd != null) {
            videoList.add(Video(fhd, "FHD (1080p)", fhd, headers = streamHeaders))
        }
        if (hd != null) {
            videoList.add(Video(hd, "HD (720p)", hd, headers = streamHeaders))
        }
        if (sd != null) {
            videoList.add(Video(sd, "SD (480p)", sd, headers = streamHeaders))
        }

        return videoList.distinctBy { it.url }
    }
}
