package com.redowan

import com.fasterxml.jackson.annotation.JsonProperty
import com.lagradost.cloudstream3.Actor
import com.lagradost.cloudstream3.Episode
import com.lagradost.cloudstream3.HomePageResponse
import com.lagradost.cloudstream3.LoadResponse
import com.lagradost.cloudstream3.LoadResponse.Companion.addActors
import com.lagradost.cloudstream3.LoadResponse.Companion.addTMDbId
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.MainPageRequest
import com.lagradost.cloudstream3.Score
import com.lagradost.cloudstream3.SearchResponse
import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream3.addDubStatus
import com.lagradost.cloudstream3.app
import com.lagradost.cloudstream3.mainPageOf
import com.lagradost.cloudstream3.newAnimeSearchResponse
import com.lagradost.cloudstream3.newEpisode
import com.lagradost.cloudstream3.newHomePageResponse
import com.lagradost.cloudstream3.newMovieLoadResponse
import com.lagradost.cloudstream3.newSubtitleFile
import com.lagradost.cloudstream3.newTvSeriesLoadResponse
import com.lagradost.cloudstream3.utils.AppUtils
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.ExtractorLinkType
import com.lagradost.cloudstream3.utils.newExtractorLink
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.jsoup.nodes.Element
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Calendar
import java.util.Locale

data class TmdbSearchResponse(val results: List<TmdbItem>?)
data class TmdbItem(
    val id: Int?,
    val title: String? = null,
    val name: String? = null,
    @JsonProperty("poster_path") val posterPath: String?,
    @JsonProperty("backdrop_path") val backdropPath: String?,
    @JsonProperty("overview") val overview: String?,
    @JsonProperty("release_date") val releaseDate: String?,
    @JsonProperty("first_air_date") val firstAirDate: String?,
    @JsonProperty("vote_average") val voteAverage: Double?,
    val videos: TmdbVideoResponse? = null,
    val credits: TmdbCreditsResponse? = null
)

data class TmdbVideoResponse(val results: List<TmdbVideo>?)
data class TmdbVideo(val key: String?, val site: String?, val type: String?)
data class TmdbCreditsResponse(val cast: List<TmdbCast>?)
data class TmdbCast(
    val name: String?,
    @JsonProperty("profile_path") val profilePath: String?,
    val character: String?
)

data class TmdbSeasonResponse(
    val episodes: List<TmdbEpisode>? = null
)

data class TmdbEpisode(
    @JsonProperty("episode_number") val episodeNumber: Int? = null,
    val name: String? = null,
    val overview: String? = null,
    @JsonProperty("still_path") val stillPath: String? = null
)

data class VideoVariant(
    val url: String,
    val label: String
)

data class RawEpisode(
    val link: String,
    val rawName: String,
    val season: Int,
    val episode: Int
)

open class BdixDhakaFlix14Provider : MainAPI() {
    override var mainUrl = "http://172.16.50.14"
    override var name = "(BDIX) DhakaFlix 14"
    override val hasMainPage = true
    override val hasDownloadSupport = true
    override val hasQuickSearch = true
    override val instantLinkLoading = true
    override var lang = "bn"
    override val supportedTypes = setOf(
        TvType.Movie, TvType.AnimeMovie, TvType.TvSeries, TvType.Anime, TvType.Cartoon
    )

    open val year: Int = Calendar.getInstance().get(Calendar.YEAR)
    open val tvSeriesKeyword: List<String>? = listOf("KOREAN%20TV%20%26%20WEB%20Series", "TV-WEB-Series")
    open val serverName: String = "DHAKA-FLIX-14"

    protected val videoRegex = Regex("""(?i)\.(mkv|mp4|avi|webm|m4v)$""")
    protected val subtitleRegex = Regex("""(?i)\.(srt|ass|ssa|vtt)$""")
    private val seasonNumRegex = Regex("""(?i)(?:season|s)\s*0*(\d+)""")
    private val seasonInFileRegex = Regex("""(?i)\bs0*(\d+)[\s._-]*e0*\d+""")
    private val episodeNumRegex = Regex("""(?i)(?:s\d+[\s._-]*e0*(\d+)|\b(?:ep(?:isode)?|e)[\s._-]*0*(\d+))""")

    override val mainPage = mainPageOf(
        "recently-added:English Movies (1080p)/($year) 1080p/" to "Recently Added English ($year)",
        "Animation Movies (1080p)/" to "Animation Movies",
        "English Movies (1080p)/($year) 1080p/" to "English Movies ($year)",
        "Hindi Movies/($year)/" to "Hindi Movies ($year)",
        "IMDb Top-250 Movies/" to "IMDb Top-250 Movies",
        "SOUTH INDIAN MOVIES/Hindi Dubbed/($year)/" to "Hindi Dubbed ($year)",
        "SOUTH INDIAN MOVIES/South Movies/$year/" to "South Movies ($year)",
        "KOREAN TV %26 WEB Series/" to "Korean TV & WEB Series",
        "random:IMDb Top-250 Movies/" to "Surprise Me (Top-250 Picks)"
    )

    protected fun hostFromUrl(url: String): String {
        return Regex("""^(https?://[^/]+)""").find(url)?.groupValues?.get(1) ?: mainUrl
    }

    private fun extractYear(title: String): String? {
        return Regex("""[\[(]((?:19|20)\d{2})[\])]""").find(title)?.groupValues?.get(1)
    }

    private fun cleanTitle(title: String): String {
        val cleaned = title
            .replace(Regex("""^\d{1,3}\.\s*"""), "")
            .replace(Regex("""\s*[\[(][^)\]]*?(?:19|20)\d{2}[^)\]]*?[\])].*$"""), "")
            .replace(
                Regex(
                    """\s*[\[(]\s*(?:TV|WEB|Anime|Cartoon|OVA|Series|Season\s*\d|S\d{1,2}|Complete|Mini|Dual|Multi|Hindi|English|Japanese|Korean|Bangla|ESub|Subbed|Dubbed|1080p|720p|480p|2160p|4K|BluRay|HDRip|WEB-DL|WEBRip|Uncut|Extended|Remastered|Director)[^)\]]*[\])]""",
                    RegexOption.IGNORE_CASE
                ),
                ""
            )
            .replace(Regex("""\s+(?:1080p|720p|480p|2160p|4K)\b.*$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*-\s*(?:The\s+Movie|Encore|Special|OVA|Complete)\s*$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*-\s*"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        return cleaned.ifBlank { title.trim() }
    }

    private fun resolveOfficialTitle(meta: TmdbItem?, rawName: String): String {
        return meta?.title?.takeIf { it.isNotBlank() }
            ?: meta?.name?.takeIf { it.isNotBlank() }
            ?: rawName
    }

    private fun parseEpisodeNumber(fileName: String): Int? {
        val match = episodeNumRegex.find(fileName) ?: return null
        val num = (match.groupValues[1].ifBlank { match.groupValues[2] }).toIntOrNull() ?: return null
        return num.takeIf { it in 0..1899 }
    }

    protected fun detectTvType(url: String, isTv: Boolean): TvType {
        val isAnimated = url.contains("Anime", ignoreCase = true) ||
            url.contains("Cartoon", ignoreCase = true) ||
            url.contains("Animation", ignoreCase = true)
        return when {
            isAnimated && isTv -> TvType.Anime
            isAnimated && !isTv -> TvType.AnimeMovie
            isTv -> TvType.TvSeries
            else -> TvType.Movie
        }
    }

    protected suspend fun getExternalMetadata(
        rawName: String,
        isTv: Boolean,
        fullDetails: Boolean = false
    ): TmdbItem? {
        val clean = cleanTitle(rawName)
        if (clean.isBlank()) return null
        val releaseYear = extractYear(rawName)
        val type = if (isTv) "tv" else "movie"
        val apiKey = "e6333b32409e02a4a6eba6fb7ff866bb"

        return try {
            var search = if (!isTv && releaseYear != null) {
                app.get(
                    "https://api.themoviedb.org/3/search/$type",
                    params = mapOf(
                        "api_key" to apiKey,
                        "query" to clean,
                        "year" to releaseYear
                    ),
                    timeout = 10,
                    cacheTime = 60
                ).parsed<TmdbSearchResponse>().results?.firstOrNull()
            } else null

            if (search == null) {
                search = app.get(
                    "https://api.themoviedb.org/3/search/$type",
                    params = mapOf(
                        "api_key" to apiKey,
                        "query" to clean
                    ),
                    timeout = 10,
                    cacheTime = 60
                ).parsed<TmdbSearchResponse>().results?.firstOrNull()
            }

            if (fullDetails && search?.id != null) {
                app.get(
                    "https://api.themoviedb.org/3/$type/${search.id}",
                    params = mapOf(
                        "api_key" to apiKey,
                        "append_to_response" to "videos,credits"
                    ),
                    cacheTime = 60
                ).parsed<TmdbItem>()
            } else {
                search
            }
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun getTmdbSeasonEpisodes(tmdbId: Int, seasonNum: Int): Map<Int, TmdbEpisode> {
        val apiKey = "e6333b32409e02a4a6eba6fb7ff866bb"
        return try {
            val season = app.get(
                "https://api.themoviedb.org/3/tv/$tmdbId/season/$seasonNum",
                params = mapOf(
                    "api_key" to apiKey
                ),
                timeout = 10,
                cacheTime = 60
            ).parsed<TmdbSeasonResponse>()
            season.episodes
                ?.mapNotNull { ep -> ep.episodeNumber?.let { num -> num to ep } }
                ?.toMap()
                ?: emptyMap()
        } catch (_: Exception) {
            emptyMap()
        }
    }

    protected suspend fun getLocalPoster(url: String): String? {
        val baseHost = hostFromUrl(url)
        return try {
            val doc = app.get(url, cacheTime = 60).document
            val allImages = doc.select("td.fb-n > a[href~=(?i)\\.(png|jpe?g|webp)]").map { it.attr("href") }
            val posterPath = allImages.find { img ->
                val lower = img.lowercase()
                lower.contains("a_al_") || lower.contains("a11") || lower.contains("poster") || lower.contains("folder")
            } ?: allImages.firstOrNull()
            if (posterPath != null) {
                if (posterPath.startsWith("http")) posterPath else baseHost + posterPath
            } else null
        } catch (_: Exception) {
            null
        }
    }

    override suspend fun getMainPage(
        page: Int, request: MainPageRequest
    ): HomePageResponse = coroutineScope {
        val pageSize = 20
        var pathData = request.data
        val sortNewest = pathData.startsWith("recently-added:")
        val shuffleItems = pathData.startsWith("random:")
        pathData = pathData.removePrefix("recently-added:").removePrefix("random:")

        val doc = app.get("$mainUrl/$serverName/$pathData").document
        var allRows = doc.select("tbody > tr:gt(1)").filter { row ->
            val href = row.selectFirst("td.fb-n > a")?.attr("href") ?: ""
            href.isNotBlank() && !videoRegex.containsMatchIn(href)
        }

        if (sortNewest) {
            allRows = allRows.sortedByDescending { row ->
                row.selectFirst("td.fb-d")?.text()?.trim() ?: ""
            }
        } else if (shuffleItems) {
            allRows = allRows.shuffled()
        }

        val fromIndex = (page - 1) * pageSize
        if (fromIndex >= allRows.size) {
            return@coroutineScope newHomePageResponse(request.name, emptyList(), false)
        }

        val pageRows = allRows.drop(fromIndex).take(pageSize)
        val home = pageRows.map { post ->
            async { getPostResult(post, mainUrl) }
        }.awaitAll().filterNotNull()

        val hasNext = !shuffleItems && (fromIndex + pageSize) < allRows.size
        newHomePageResponse(request.name, home, hasNext)
    }

    protected suspend fun getPostResult(
        post: Element,
        baseHost: String = mainUrl,
        namePrefix: String = "",
        skipMetadata: Boolean = false
    ): SearchResponse? {
        val folderHtml = post.selectFirst("td.fb-n > a") ?: return null
        val rawName = folderHtml.text().trim()
        val href = folderHtml.attr("href")
        if (rawName.isBlank() || href.isBlank() || videoRegex.containsMatchIn(href)) return null

        val url = if (href.startsWith("http")) href else baseHost + href
        val isTv = containsAnyLoop(url, tvSeriesKeyword)
        val tvType = detectTvType(url, isTv)

        if (skipMetadata) {
            val displayName = if (namePrefix.isNotBlank()) "$namePrefix $rawName" else rawName
            return newAnimeSearchResponse(displayName, url, tvType) {
                addDubStatus(
                    dubExist = rawName.contains("Dual", ignoreCase = true),
                    subExist = rawName.contains("ESub", ignoreCase = true)
                )
            }
        }

        val meta = getExternalMetadata(rawName, isTv)
        val tmdbPoster = meta?.posterPath?.let { "https://image.tmdb.org/t/p/w500$it" }
        val finalPoster = tmdbPoster ?: getLocalPoster(url)
        val resolvedTitle = resolveOfficialTitle(meta, rawName)
        val displayName = if (namePrefix.isNotBlank()) "$namePrefix $resolvedTitle" else resolvedTitle

        return newAnimeSearchResponse(displayName, url, tvType) {
            this.posterUrl = finalPoster
            this.score = Score.from10(meta?.voteAverage)
            addDubStatus(
                dubExist = rawName.contains("Dual", ignoreCase = true),
                subExist = rawName.contains("ESub", ignoreCase = true)
            )
        }
    }

    protected fun buildSearchRegex(query: String): String {
        return query.trim()
            .split(Regex("""[\s._-]+"""))
            .filter { it.isNotBlank() }
            .joinToString("""[\s._-]+""") { part ->
                part.replace(Regex("""([\\^$.|?*+()\[\]{}])"""), """\\$1""")
            }
    }

    protected suspend fun searchSingleServer(
        host: String,
        srvName: String,
        query: String,
        limit: Int = 30,
        namePrefix: String = "",
        skipMetadata: Boolean = false
    ): List<SearchResponse> = coroutineScope {
        val cleanQuery = query.trim()
        if (cleanQuery.isBlank()) return@coroutineScope emptyList()

        val escapedPattern = buildSearchRegex(cleanQuery)
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")

        val body =
            "{\"action\":\"get\",\"search\":{\"href\":\"/$srvName/\",\"pattern\":\"$escapedPattern\",\"ignorecase\":true}}"
                .toRequestBody("application/json".toMediaType())
        val doc = try {
            app.post("$host/$srvName/", requestBody = body, timeout = 12).text
        } catch (_: Exception) {
            return@coroutineScope emptyList()
        }
        val searchJson = try {
            AppUtils.parseJson<SearchResult>(doc)
        } catch (_: Exception) {
            return@coroutineScope emptyList()
        }

        val folderResults = searchJson.search
            .filter { it.size == null }
            .filterNot { post ->
                nameFromUrl(post.href).matches(Regex("""(?i)^season\s*\d+$"""))
            }
            .take(limit)

        folderResults.map { post ->
            async {
                val href = post.href
                val rawName = nameFromUrl(href)
                val url = if (href.startsWith("http")) href else host + href
                val isTv = containsAnyLoop(url, tvSeriesKeyword)
                val tvType = detectTvType(url, isTv)

                if (skipMetadata) {
                    val displayName = if (namePrefix.isNotBlank()) "$namePrefix $rawName" else rawName
                    newAnimeSearchResponse(displayName, url, tvType) {
                        addDubStatus(
                            dubExist = rawName.contains("Dual", ignoreCase = true),
                            subExist = rawName.contains("ESub", ignoreCase = true)
                        )
                    }
                } else {
                    val meta = getExternalMetadata(rawName, isTv)
                    val tmdbPoster = meta?.posterPath?.let { "https://image.tmdb.org/t/p/w500$it" }
                    val finalPoster = tmdbPoster ?: getLocalPoster(url)
                    val resolvedTitle = resolveOfficialTitle(meta, rawName)
                    val displayName = if (namePrefix.isNotBlank()) "$namePrefix $resolvedTitle" else resolvedTitle

                    newAnimeSearchResponse(displayName, url, tvType) {
                        this.posterUrl = finalPoster
                        this.score = Score.from10(meta?.voteAverage)
                        addDubStatus(
                            dubExist = rawName.contains("Dual", ignoreCase = true),
                            subExist = rawName.contains("ESub", ignoreCase = true)
                        )
                    }
                }
            }
        }.awaitAll()
    }

    override suspend fun quickSearch(query: String): List<SearchResponse> {
        return searchSingleServer(mainUrl, serverName, query, limit = 15, skipMetadata = true)
    }

    override suspend fun search(query: String): List<SearchResponse> {
        return searchSingleServer(mainUrl, serverName, query, limit = 30, skipMetadata = false)
    }

    private val nameRegex = Regex(""".*/([^/]+)(?:/[^/]*)*$""")
    protected fun nameFromUrl(href: String): String {
        val hrefDecoded = URLDecoder.decode(href, StandardCharsets.UTF_8.toString())
        return nameRegex.find(hrefDecoded)?.groups?.get(1)?.value ?: hrefDecoded
    }

    private fun extractQualityAndSize(fileName: String, sizeText: String): String {
        val quality = Regex("""(?i)(2160p|4K|1080p|720p|480p)""").find(fileName)?.groupValues?.get(1)?.uppercase()
            ?: "Direct"
        val cleanSize = sizeText.trim().takeIf { it.isNotBlank() && it != "-" }
        return if (cleanSize != null) "$quality ($cleanSize)" else quality
    }

    private suspend fun getSiblingRecommendations(url: String, currentTitle: String): List<SearchResponse> {
        return try {
            val trimmed = url.trimEnd('/')
            val lastSlash = trimmed.lastIndexOf('/')
            if (lastSlash <= 8) return emptyList()
            val parentUrl = trimmed.substring(0, lastSlash + 1)
            val baseHost = hostFromUrl(url)

            val parentDoc = app.get(parentUrl, cacheTime = 60).document
            val siblings = parentDoc.select("tbody > tr:gt(1)").filter { row ->
                val a = row.selectFirst("td.fb-n > a")
                val title = a?.text()?.trim() ?: ""
                val href = a?.attr("href") ?: ""
                title.isNotBlank() &&
                    !title.equals(currentTitle, ignoreCase = true) &&
                    href.isNotBlank() &&
                    !videoRegex.containsMatchIn(href)
            }.shuffled().take(8)

            coroutineScope {
                siblings.map { row ->
                    async { getPostResult(row, baseHost, skipMetadata = true) }
                }.awaitAll().filterNotNull()
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    override suspend fun load(url: String): LoadResponse = coroutineScope {
        val baseHost = hostFromUrl(url)
        val rawName = nameFromUrl(url)
        val isTv = containsAnyLoop(url, tvSeriesKeyword)
        val tvType = detectTvType(url, isTv)

        val docDeferred = async { app.get(url).document }
        val metaDeferred = async { getExternalMetadata(rawName, isTv, fullDetails = true) }
        val recsDeferred = async { getSiblingRecommendations(url, rawName) }

        val doc = docDeferred.await()
        val meta = metaDeferred.await()
        val siblingRecs = recsDeferred.await()

        val officialTitle = resolveOfficialTitle(meta, rawName)
        val tmdbPoster = meta?.posterPath?.let { "https://image.tmdb.org/t/p/w500$it" }
        val tmdbBackdrop = meta?.backdropPath?.let { "https://image.tmdb.org/t/p/w1280$it" }

        val allImages = doc.select("td.fb-n > a[href~=(?i)\\.(png|jpe?g|webp)]").map { it.attr("href") }
        val posterPath = allImages.find { img ->
            val lower = img.lowercase()
            lower.contains("a_al_") || lower.contains("a11") || lower.contains("poster") || lower.contains("folder")
        } ?: allImages.firstOrNull()

        val localPoster = if (posterPath != null) {
            if (posterPath.startsWith("http")) posterPath else baseHost + posterPath
        } else null
        val finalPoster = tmdbPoster ?: localPoster

        val tableHtml = doc.select("tbody > tr:gt(1)")

        if (isTv) {
            val rawEpisodes = mutableListOf<RawEpisode>()
            val seasonFolders = mutableListOf<Pair<String, Int>>()
            var fallbackSeasonNum = 0
            var fallbackRootEpNum = 0

            tableHtml.forEach { row ->
                val aHtml = row.selectFirst("td.fb-n > a") ?: return@forEach
                val href = aHtml.attr("href")
                if (href.isBlank()) return@forEach
                val link = if (href.startsWith("http")) href else baseHost + href
                val itemName = aHtml.text().trim()

                if (row.selectFirst("td.fb-i > img")?.attr("alt") == "folder") {
                    fallbackSeasonNum++
                    val parsedSeason = seasonNumRegex.find(itemName)?.groupValues?.get(1)?.toIntOrNull()
                        ?: fallbackSeasonNum
                    seasonFolders.add(Pair(link, parsedSeason))
                } else if (videoRegex.containsMatchIn(href) && !itemName.contains("sample", ignoreCase = true)) {
                    fallbackRootEpNum++
                    val parsedSeason = seasonInFileRegex.find(itemName)?.groupValues?.get(1)?.toIntOrNull() ?: 1
                    val parsedEp = parseEpisodeNumber(itemName) ?: fallbackRootEpNum
                    rawEpisodes.add(RawEpisode(link, itemName, parsedSeason, parsedEp))
                }
            }

            if (seasonFolders.isNotEmpty()) {
                val extractedSeasons = seasonFolders.map { (seasonLink, sNum) ->
                    async { seasonExtractorRaw(seasonLink, sNum) }
                }.awaitAll()

                extractedSeasons.forEach { rawEpisodes.addAll(it) }
            }

            val neededSeasons = rawEpisodes.map { it.season }.distinct().take(20)
            val tmdbId = meta?.id
            val tmdbEpisodesBySeason: Map<Int, Map<Int, TmdbEpisode>> =
                if (tmdbId != null && neededSeasons.isNotEmpty()) {
                    neededSeasons.map { sNum ->
                        async { sNum to getTmdbSeasonEpisodes(tmdbId, sNum) }
                    }.awaitAll().toMap()
                } else {
                    emptyMap()
                }

            val episodesData = rawEpisodes.map { raw ->
                val tmdbEp = tmdbEpisodesBySeason[raw.season]?.get(raw.episode)
                val officialEpName = tmdbEp?.name?.takeIf { it.isNotBlank() }
                val epTitle = officialEpName ?: raw.rawName
                val epThumb = tmdbEp?.stillPath?.let { "https://image.tmdb.org/t/p/w500$it" }
                val epDescription = if (officialEpName != null) {
                    listOfNotNull(
                        tmdbEp?.overview?.takeIf { it.isNotBlank() },
                        "File: ${raw.rawName}"
                    ).joinToString("\n\n")
                } else {
                    tmdbEp?.overview?.takeIf { it.isNotBlank() }
                }

                newEpisode(raw.link) {
                    this.name = epTitle
                    this.season = raw.season
                    this.episode = raw.episode
                    if (epThumb != null) this.posterUrl = epThumb
                    if (epDescription != null) this.description = epDescription
                }
            }.sortedWith(compareBy({ it.season ?: 1 }, { it.episode ?: Int.MAX_VALUE }, { it.name }))

            newTvSeriesLoadResponse(officialTitle, url, tvType, episodesData) {
                this.posterUrl = finalPoster
                this.backgroundPosterUrl = tmdbBackdrop
                this.plot = meta?.overview
                this.year = (meta?.firstAirDate ?: meta?.releaseDate)?.split("-")?.firstOrNull()?.toIntOrNull()
                this.score = Score.from10(meta?.voteAverage)
                this.recommendations = siblingRecs
                meta?.id?.let { addTMDbId(it.toString()) }
                addActors(
                    meta?.credits?.cast?.map {
                        Actor(
                            it.name ?: "",
                            it.profilePath?.let { path -> "https://image.tmdb.org/t/p/w500$path" }
                        )
                    }
                )
            }
        } else {
            val variants = tableHtml.mapNotNull { row ->
                val a = row.selectFirst("td.fb-n > a") ?: return@mapNotNull null
                val href = a.attr("href")
                val fileName = a.text().trim()
                if (!videoRegex.containsMatchIn(href) || fileName.contains("sample", ignoreCase = true)) {
                    return@mapNotNull null
                }
                val link = if (href.startsWith("http")) href else baseHost + href
                val sizeText = row.selectFirst("td.fb-s")?.text() ?: ""
                VideoVariant(link, extractQualityAndSize(fileName, sizeText))
            }

            val movieData = when {
                variants.size > 1 -> variants.joinToString("|||") { "${it.label}:::${it.url}" }
                variants.size == 1 -> variants.first().url
                else -> {
                    val fallbackHref = tableHtml.selectFirst("td.fb-n > a[href~=(?i)\\.(mkv|mp4|avi|webm|m4v)]")
                        ?.attr("href") ?: ""
                    if (fallbackHref.startsWith("http")) fallbackHref else baseHost + fallbackHref
                }
            }

            newMovieLoadResponse(officialTitle, url, tvType, movieData) {
                this.posterUrl = finalPoster
                this.backgroundPosterUrl = tmdbBackdrop
                this.plot = meta?.overview
                this.year = meta?.releaseDate?.split("-")?.firstOrNull()?.toIntOrNull()
                this.score = Score.from10(meta?.voteAverage)
                this.recommendations = siblingRecs
                meta?.id?.let { addTMDbId(it.toString()) }
                addActors(
                    meta?.credits?.cast?.map {
                        Actor(
                            it.name ?: "",
                            it.profilePath?.let { path -> "https://image.tmdb.org/t/p/w500$path" }
                        )
                    }
                )
            }
        }
    }

    private suspend fun seasonExtractorRaw(url: String, seasonNum: Int): List<RawEpisode> {
        val baseHost = hostFromUrl(url)
        val doc = try {
            app.get(url).document
        } catch (_: Exception) {
            return emptyList()
        }
        val list = mutableListOf<RawEpisode>()
        var fallbackEpNum = 0
        doc.select("tbody > tr:gt(1) > td.fb-n > a").forEach { a ->
            val href = a.attr("href")
            val name = a.text().trim()
            if (videoRegex.containsMatchIn(href) && !name.contains("sample", ignoreCase = true)) {
                fallbackEpNum++
                val parsedEp = parseEpisodeNumber(name) ?: fallbackEpNum
                val link = if (href.startsWith("http")) href else baseHost + href
                list.add(RawEpisode(link, name, seasonNum, parsedEp))
            }
        }
        return list
    }

    protected fun containsAnyLoop(text: String, keyword: List<String>?): Boolean {
        if (!keyword.isNullOrEmpty()) {
            for (item in keyword) {
                if (text.contains(item, ignoreCase = true)) {
                    return true
                }
            }
        }
        return false
    }

    private suspend fun loadFolderSubtitles(
        videoUrl: String,
        subtitleCallback: (SubtitleFile) -> Unit
    ) {
        try {
            val lastSlash = videoUrl.lastIndexOf('/')
            if (lastSlash <= 8) return
            val folderUrl = videoUrl.substring(0, lastSlash + 1)
            val baseHost = hostFromUrl(videoUrl)
            val videoBaseName = URLDecoder.decode(
                videoUrl.substring(lastSlash + 1),
                StandardCharsets.UTF_8.toString()
            ).substringBeforeLast('.')

            val doc = app.get(folderUrl, cacheTime = 60).document
            val rows = doc.select("tbody > tr:gt(1)")
            val videoCount = rows.count { row ->
                val href = row.selectFirst("td.fb-n > a")?.attr("href") ?: ""
                videoRegex.containsMatchIn(href)
            }

            rows.forEach { row ->
                val a = row.selectFirst("td.fb-n > a") ?: return@forEach
                val href = a.attr("href")
                if (!subtitleRegex.containsMatchIn(href)) return@forEach

                val subFileName = a.text().trim()
                val subBaseName = subFileName.substringBeforeLast('.')
                if (videoCount <= 1 || subBaseName.startsWith(videoBaseName, ignoreCase = true)) {
                    val subUrl = if (href.startsWith("http")) href else baseHost + href
                    val langTag = subBaseName
                        .removePrefix(videoBaseName)
                        .trim('.', '-', '_', ' ')
                        .ifBlank { "External Subtitle" }
                        .replaceFirstChar { it.titlecase(Locale.getDefault()) }
                    subtitleCallback.invoke(newSubtitleFile(langTag, subUrl))
                }
            }
        } catch (_: Exception) {
        }
    }

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val variants = data.split("|||").filter { it.isNotBlank() }.map { entry ->
            if (entry.contains(":::")) {
                val parts = entry.split(":::", limit = 2)
                VideoVariant(url = parts[1], label = parts[0])
            } else {
                VideoVariant(url = entry, label = "Direct")
            }
        }

        variants.firstOrNull()?.url?.let { firstUrl ->
            loadFolderSubtitles(firstUrl, subtitleCallback)
        }

        variants.forEach { variant ->
            callback.invoke(
                newExtractorLink(
                    source = this.name,
                    name = "${this.name} • ${variant.label}",
                    url = variant.url,
                    type = ExtractorLinkType.VIDEO
                )
            )
        }
        return variants.isNotEmpty()
    }

    data class SearchResult(
        val search: List<Search>
    )

    data class Search(
        val fetched: Boolean,
        val href: String,
        val managed: Boolean,
        val size: Long?,
        val time: Long
    )
}
