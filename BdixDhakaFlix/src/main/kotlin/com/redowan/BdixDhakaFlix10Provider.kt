package com.redowan

import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream3.mainPageOf

class BdixDhakaFlix10Provider : BdixDhakaFlix14Provider() {
    override var mainUrl = "http://172.16.50.10"
    override var name = "(BDIX) DhakaFlix 10"
    override val tvSeriesKeyword: List<String> =
        listOf("Anime", "Cartoon", "Awards", "WWE", "AEW", "Documentary", "Tutorial")
    override val serverName: String = "DHAKA-FLIX-10"
    override val supportedTypes = setOf(
        TvType.Anime,
        TvType.Cartoon,
        TvType.TvSeries,
        TvType.AnimeMovie,
        TvType.Movie
    )
    override val mainPage = mainPageOf(
        "recently-added:Anime%20%26%20Cartoon%20TV%20Series/Anime-TV%20Series%20%E2%99%A5%20%20A%20%20%E2%80%94%20%20F/" to "Recently Added Anime (A — F)",
        "Anime%20%26%20Cartoon%20TV%20Series/Anime-TV%20Series%20%E2%98%85%20%200%20%20%E2%80%94%20%209/" to "Anime & Cartoon (0 — 9)",
        "Anime%20%26%20Cartoon%20TV%20Series/Anime-TV%20Series%20%E2%99%A5%20%20A%20%20%E2%80%94%20%20F/" to "Anime & Cartoon (A — F)",
        "Anime%20%26%20Cartoon%20TV%20Series/Anime-TV%20Series%20%E2%99%A5%20%20G%20%20%E2%80%94%20%20M/" to "Anime & Cartoon (G — M)",
        "Anime%20%26%20Cartoon%20TV%20Series/Anime-TV%20Series%20%E2%99%A6%20%20N%20%20%E2%80%94%20%20S/" to "Anime & Cartoon (N — S)",
        "Anime%20%26%20Cartoon%20TV%20Series/Anime-TV%20Series%20%E2%99%A6%20%20T%20%20%E2%80%94%20%20Z/" to "Anime & Cartoon (T — Z)",
        "Documentary/" to "Documentary",
        "Awards%20%26%20TV%20Shows/" to "Awards & TV Shows",
        "WWE%20%26%20AEW%20Wrestling/" to "WWE & AEW Wrestling",
        "random:Anime%20%26%20Cartoon%20TV%20Series/Anime-TV%20Series%20%E2%99%A5%20%20A%20%20%E2%80%94%20%20F/" to "Random Anime Picks"
    )
}
