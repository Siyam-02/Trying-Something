package com.redowan

import com.lagradost.cloudstream3.HomePageResponse
import com.lagradost.cloudstream3.MainPageRequest
import com.lagradost.cloudstream3.SearchResponse
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream3.app
import com.lagradost.cloudstream3.mainPageOf
import com.lagradost.cloudstream3.newHomePageResponse
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

class BdixDhakaFlixAllProvider : BdixDhakaFlix14Provider() {
    override var mainUrl = "http://172.16.50.14"
    override var name = "(BDIX) DhakaFlix All-in-One"
    override val serverName: String = "DHAKA-FLIX-14"
    override val tvSeriesKeyword: List<String> = listOf(
        "TV-WEB-Series",
        "KOREAN%20TV%20%26%20WEB%20Series",
        "KOREAN",
        "Anime",
        "Cartoon",
        "Awards",
        "WWE",
        "AEW",
        "Documentary",
        "Tutorial"
    )
    override val supportedTypes = setOf(
        TvType.Movie,
        TvType.AnimeMovie,
        TvType.TvSeries,
        TvType.Anime,
        TvType.Cartoon
    )

    private val servers = listOf(
        Triple("http://172.16.50.14", "DHAKA-FLIX-14", "[DF-14]"),
        Triple("http://172.16.50.10", "DHAKA-FLIX-10", "[DF-10]"),
        Triple("http://172.16.50.12", "DHAKA-FLIX-12", "[DF-12]"),
        Triple("http://172.16.50.7", "DHAKA-FLIX-7", "[DF-7]")
    )

    override val mainPage = mainPageOf(
        "http://172.16.50.14/DHAKA-FLIX-14/English Movies (1080p)/($year) 1080p/" to "English Movies ($year)",
        "http://172.16.50.14/DHAKA-FLIX-14/Animation Movies (1080p)/" to "Animation Movies",
        "http://172.16.50.10/DHAKA-FLIX-10/Anime%20%26%20Cartoon%20TV%20Series/Anime-TV%20Series%20%E2%99%A5%20%20A%20%20%E2%80%94%20%20F/" to "Anime & Cartoon Series",
        "http://172.16.50.12/DHAKA-FLIX-12/TV-WEB-Series/TV Series ♥%20 A%20 —%20 L/" to "TV & WEB Series",
        "http://172.16.50.14/DHAKA-FLIX-14/Hindi Movies/($year)/" to "Hindi Movies ($year)",
        "http://172.16.50.7/DHAKA-FLIX-7/Foreign Language Movies/Japanese Language/" to "Japanese Movies"
    )

    override suspend fun getMainPage(
        page: Int, request: MainPageRequest
    ): HomePageResponse = coroutineScope {
        val pageSize = 15
        val fullUrl = request.data
        val baseHost = hostFromUrl(fullUrl)
        val doc = app.get(fullUrl, cacheTime = 15, timeout = 5).document
        val allRows = doc.select("tbody > tr:gt(1)").filter { row ->
            val href = row.selectFirst("td.fb-n > a")?.attr("href") ?: ""
            href.isNotBlank() && !videoRegex.containsMatchIn(href)
        }
        val fromIndex = (page - 1) * pageSize
        if (fromIndex >= allRows.size) {
            return@coroutineScope newHomePageResponse(request.name, emptyList(), false)
        }
        val pageRows = allRows.drop(fromIndex).take(pageSize)
        val home = pageRows.map { post ->
            async { getPostResult(post, baseHost, metadataTimeoutMs = 2000L) }
        }.awaitAll().filterNotNull()
        val hasNext = (fromIndex + pageSize) < allRows.size
        newHomePageResponse(request.name, home, hasNext)
    }

    override suspend fun quickSearch(query: String): List<SearchResponse> = coroutineScope {
        servers.map { (host, srv, tag) ->
            async {
                searchSingleServer(
                    host,
                    srv,
                    query,
                    limit = 6,
                    namePrefix = tag,
                    skipMetadata = true
                )
            }
        }.awaitAll().flatten()
    }

    override suspend fun search(query: String): List<SearchResponse> = coroutineScope {
        servers.map { (host, srv, tag) ->
            async {
                searchSingleServer(
                    host,
                    srv,
                    query,
                    limit = 8,
                    namePrefix = tag,
                    skipMetadata = false,
                    enrichLimit = 4
                )
            }
        }.awaitAll().flatten()
    }
}
