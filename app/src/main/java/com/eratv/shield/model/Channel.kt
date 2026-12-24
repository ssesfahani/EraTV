package com.eratv.shield.model

import kotlinx.serialization.Serializable

@Serializable
enum class ChannelMediaFormat {
    TV_ONLY,
    MOVIES_ONLY,
    MIXED
}

@Serializable
data class VirtualChannel(
    val id: String,
    val number: Int,
    val callSign: String,
    val name: String,
    val description: String,
    val era: Era,
    val primaryGenre: Genre,
    val genres: Set<Genre>,
    val mediaFormat: ChannelMediaFormat,
    val accentHex: Long,
    val tmdbNetworkIds: List<Int> = emptyList(),
    val tmdbTvGenreOverride: List<Int>? = null,
    val tmdbMovieGenreOverride: List<Int>? = null,
    val logoUrl: String? = null,
    val tintLogoWhite: Boolean = true
) {
    fun matchesGenre(filter: Genre): Boolean {
        if (filter == Genre.ALL) return true
        if (filter == Genre.MOVIES) {
            return mediaFormat == ChannelMediaFormat.MOVIES_ONLY || Genre.MOVIES in genres
        }
        return filter == primaryGenre || filter in genres
    }
}

/**
 * Verified TMDB TV Network IDs and official transparent PNG logos.
 */
private object TmdbNetworks {
    private const val LOGO_BASE = "https://image.tmdb.org/t/p/w300"

    const val ABC = 2
    const val NBC = 6
    const val NICKELODEON = 13
    const val PBS = 14
    const val CBS = 16
    const val FOX = 19
    const val THE_WB = 21
    const val MTV = 33
    const val TNT = 41
    const val COMEDY_CENTRAL = 47
    const val HBO = 49
    const val DISNEY_CHANNEL = 54
    const val CARTOON_NETWORK = 56
    const val DISCOVERY = 64
    const val TBS = 68
    const val SYFY = 77
    const val ADULT_SWIM = 80
    const val FX = 88
    const val AMC = 174
    const val NETFLIX = 213
    const val CINEMAX = 359
    const val HULU = 453
    const val CRUNCHYROLL = 1112
    const val APPLE_TV = 2552

    data class LogoSpec(val url: String, val tintWhite: Boolean)

    private val logosByNetworkId = mapOf(
        ABC to LogoSpec("$LOGO_BASE/2uy2ZWcplrSObIyt4x0Y9rkG6qO.png", tintWhite = true),
        NBC to LogoSpec("$LOGO_BASE/cm111bsDVlYaC1foL0itvEI4yLG.png", tintWhite = false),
        NICKELODEON to LogoSpec("$LOGO_BASE/aYkLXz4dxHgOrFNH7Jv7Cpy56Ms.png", tintWhite = false),
        PBS to LogoSpec("$LOGO_BASE/4Fn4eQmEmJZ9YWjiIhZ6cF1QHAi.png", tintWhite = true),
        CBS to LogoSpec("$LOGO_BASE/wju8KhOUsR5y4bH9p3Jc50hhaLO.png", tintWhite = true),
        FOX to LogoSpec("$LOGO_BASE/1DSpHrWyOORkL9N2QHX7Adt31mQ.png", tintWhite = true),
        THE_WB to LogoSpec("$LOGO_BASE/9GlDHjQj9c2dkfARCR3zlH87R66.png", tintWhite = false),
        MTV to LogoSpec("$LOGO_BASE/w4qtv7xBkSVsbOQdSzjUjlyOuSr.png", tintWhite = false),
        TNT to LogoSpec("$LOGO_BASE/6ISsKwa2XUhSC6oBtHZjYf6xFqv.png", tintWhite = true),
        COMEDY_CENTRAL to LogoSpec("$LOGO_BASE/6ooPjtXufjsoskdJqj6pxuvHEno.png", tintWhite = true),
        HBO to LogoSpec("$LOGO_BASE/tuomPhY2UtuPTqqFnKMVHvSb724.png", tintWhite = true),
        DISNEY_CHANNEL to LogoSpec("$LOGO_BASE/9AxUB1RdRnm0r5ki8Thb69Jo9Ma.png", tintWhite = false),
        CARTOON_NETWORK to LogoSpec("$LOGO_BASE/c5OC6oVCg6QP4eqzW6XIq17CQjI.png", tintWhite = true),
        DISCOVERY to LogoSpec("$LOGO_BASE/tmttRFo2OiXQD0EHMxxlw8EzUuZ.png", tintWhite = true),
        TBS to LogoSpec("$LOGO_BASE/65r0kR6MfOBYF0gEQsJGM6v5fEG.png", tintWhite = true),
        SYFY to LogoSpec("$LOGO_BASE/iYfrkobwDhTOFJ4AXYPSLIEeaAT.png", tintWhite = true),
        ADULT_SWIM to LogoSpec("$LOGO_BASE/tHZPHOLc6iF27G34cAZGPsMtMSy.png", tintWhite = true),
        FX to LogoSpec("$LOGO_BASE/aexGjtcs42DgRtZh7zOxayiry4J.png", tintWhite = true),
        AMC to LogoSpec("$LOGO_BASE/pmvRmATOCaDykE6JrVoeYxlFHw3.png", tintWhite = true),
        NETFLIX to LogoSpec("$LOGO_BASE/wwemzKWzjKYJFfCeiB57q3r4Bcm.png", tintWhite = false),
        CINEMAX to LogoSpec("$LOGO_BASE/6mSHSquNpfLgDdv6VnOOvC5Uz2h.png", tintWhite = true),
        HULU to LogoSpec("$LOGO_BASE/pqUTCleNUiTLAVlelGxUgWn1ELh.png", tintWhite = false),
        CRUNCHYROLL to LogoSpec("$LOGO_BASE/qqyXcZlJQKlRmAD1TCKV7mGLQlt.png", tintWhite = false),
        APPLE_TV to LogoSpec("$LOGO_BASE/bngHRFi794mnMq34gfVcm9nDxN1.png", tintWhite = true)
    )

    fun logoFor(networkIds: List<Int>, callSign: String): LogoSpec? {
        networkIds.firstOrNull()?.let { id -> logosByNetworkId[id]?.let { return it } }
        return when (callSign.uppercase()) {
            "HBO" -> logosByNetworkId[HBO]
            "TNT" -> logosByNetworkId[TNT]
            "MAX" -> logosByNetworkId[CINEMAX]
            "TBS" -> logosByNetworkId[TBS]
            "DISC" -> logosByNetworkId[DISCOVERY]
            "CR" -> logosByNetworkId[CRUNCHYROLL]
            "SYFY", "SCIFI" -> logosByNetworkId[SYFY]
            else -> null
        }
    }
}

object ChannelDirectory {

    fun channelsFor(era: Era): List<VirtualChannel> = when (era) {
        Era.SEVENTIES -> seventiesChannels()
        Era.EIGHTIES -> eightiesChannels()
        Era.NINETIES -> ninetiesChannels()
        Era.TWO_THOUSANDS -> twoThousandsChannels()
        Era.TWENTY_TENS -> twentyTensChannels()
        Era.TWENTY_TWENTIES -> twentyTwentiesChannels()
    }

    private fun seventiesChannels(): List<VirtualChannel> = listOf(
        ch(Era.SEVENTIES, "70s_abc_kids", 701, "ABC", "ABC Saturday Morning", "Classic 70s Saturday cartoons & family adventures.", Genre.KIDS, setOf(Genre.KIDS), ChannelMediaFormat.TV_ONLY, 0xFFF59E0B, listOf(TmdbNetworks.ABC), listOf(16, 10762, 10751)),
        ch(Era.SEVENTIES, "70s_pbs", 702, "PBS", "PBS Classics", "Public television classics, kids & culture from the 1970s.", Genre.KIDS, setOf(Genre.KIDS, Genre.DOCUMENTARY), ChannelMediaFormat.TV_ONLY, 0xFF38BDF8, listOf(TmdbNetworks.PBS)),
        ch(Era.SEVENTIES, "70s_anime", 703, "ANI", "70s Classic Anime", "Iconic 1970s Japanese anime series & films.", Genre.ANIME, setOf(Genre.ANIME), ChannelMediaFormat.MIXED, 0xFFEC4899),
        ch(Era.SEVENTIES, "70s_cbs_comedy", 704, "CBS", "CBS 70s Sitcoms", "M*A*S*H, All in the Family, The Jeffersons & classic CBS comedy.", Genre.COMEDY, setOf(Genre.COMEDY), ChannelMediaFormat.TV_ONLY, 0xFF22C55E, listOf(TmdbNetworks.CBS), listOf(35)),
        ch(Era.SEVENTIES, "70s_abc_prime", 705, "ABC", "ABC Primetime", "Happy Days, Three's Company, Charlie's Angels & 70s ABC hits.", Genre.COMEDY, setOf(Genre.COMEDY, Genre.DRAMA), ChannelMediaFormat.TV_ONLY, 0xFFFB923C, listOf(TmdbNetworks.ABC)),
        ch(Era.SEVENTIES, "70s_nbc_drama", 706, "NBC", "NBC Mystery & Drama", "Columbo, The Rockford Files, Little House & 70s NBC drama.", Genre.DRAMA, setOf(Genre.DRAMA), ChannelMediaFormat.TV_ONLY, 0xFF6366F1, listOf(TmdbNetworks.NBC), listOf(18, 80, 9648)),
        ch(Era.SEVENTIES, "70s_scifi", 707, "SFI", "70s Space & Sci-Fi", "Retro sci-fi, mystery & fantasy television from the 1970s.", Genre.SCIFI, setOf(Genre.SCIFI), ChannelMediaFormat.TV_ONLY, 0xFF06B6D4),
        ch(Era.SEVENTIES, "70s_action", 708, "ACT", "70s Action & Grindhouse", "Gritty 1970s action, crime & adventure cinema.", Genre.ACTION, setOf(Genre.ACTION, Genre.MOVIES), ChannelMediaFormat.MOVIES_ONLY, 0xFFEF4444),
        ch(Era.SEVENTIES, "70s_horror", 709, "HOR", "70s Midnight Terror", "Cult 1970s horror & suspense films.", Genre.HORROR, setOf(Genre.HORROR, Genre.MOVIES), ChannelMediaFormat.MOVIES_ONLY, 0xFF9333EA),
        ch(Era.SEVENTIES, "70s_tcm", 710, "TCM", "TCM 70s Cinema", "New Hollywood masterpieces & 1970s feature films.", Genre.MOVIES, setOf(Genre.MOVIES), ChannelMediaFormat.MOVIES_ONLY, 0xFF3B82F6),
        ch(Era.SEVENTIES, "70s_comedy_mov", 711, "COM", "70s Comedy Movies", "Classic 1970s comedy feature films.", Genre.COMEDY, setOf(Genre.COMEDY, Genre.MOVIES), ChannelMediaFormat.MOVIES_ONLY, 0xFF10B981, tmdbMovieGenreOverride = listOf(35)),
        ch(Era.SEVENTIES, "70s_docs", 712, "DOC", "70s Docs & History", "1970s documentaries & historical specials.", Genre.DOCUMENTARY, setOf(Genre.DOCUMENTARY), ChannelMediaFormat.MIXED, 0xFF14B8A6)
    )

    private fun eightiesChannels(): List<VirtualChannel> = listOf(
        ch(Era.EIGHTIES, "80s_nick", 801, "NICK", "Nickelodeon (80s)", "Early Nickelodeon classics & kids favorites.", Genre.KIDS, setOf(Genre.KIDS), ChannelMediaFormat.TV_ONLY, 0xFFF97316, listOf(TmdbNetworks.NICKELODEON)),
        ch(Era.EIGHTIES, "80s_disney", 802, "DISN", "Disney Channel (80s)", "1980s Disney Channel & family adventures.", Genre.KIDS, setOf(Genre.KIDS), ChannelMediaFormat.TV_ONLY, 0xFF38BDF8, listOf(TmdbNetworks.DISNEY_CHANNEL)),
        ch(Era.EIGHTIES, "80s_toons", 803, "TOON", "80s Saturday Cartoons", "TMNT, Transformers, DuckTales, He-Man & 80s animation.", Genre.KIDS, setOf(Genre.KIDS), ChannelMediaFormat.TV_ONLY, 0xFFF59E0B),
        ch(Era.EIGHTIES, "80s_anime", 804, "ANI", "80s Retro Anime", "Dragon Ball, Akira, Macross, Saint Seiya & 80s OVAs.", Genre.ANIME, setOf(Genre.ANIME), ChannelMediaFormat.MIXED, 0xFFEC4899),
        ch(Era.EIGHTIES, "80s_nbc", 805, "NBC", "NBC Must-See 80s", "Cheers, The Golden Girls, ALF, Family Ties & 80s NBC.", Genre.COMEDY, setOf(Genre.COMEDY), ChannelMediaFormat.TV_ONLY, 0xFF22C55E, listOf(TmdbNetworks.NBC), listOf(35)),
        ch(Era.EIGHTIES, "80s_abc", 806, "ABC", "ABC 80s Primetime", "Full House, The Wonder Years, MacGyver & Roseanne.", Genre.COMEDY, setOf(Genre.COMEDY, Genre.DRAMA), ChannelMediaFormat.TV_ONLY, 0xFFFB923C, listOf(TmdbNetworks.ABC)),
        ch(Era.EIGHTIES, "80s_cbs", 807, "CBS", "CBS 80s Drama", "Magnum P.I., Murder She Wrote, Dallas & 80s CBS.", Genre.DRAMA, setOf(Genre.DRAMA), ChannelMediaFormat.TV_ONLY, 0xFF6366F1, listOf(TmdbNetworks.CBS)),
        ch(Era.EIGHTIES, "80s_fox", 808, "FOX", "FOX Launchpad", "The Simpsons, Married... with Children, 21 Jump Street.", Genre.COMEDY, setOf(Genre.COMEDY, Genre.DRAMA), ChannelMediaFormat.TV_ONLY, 0xFFEAB308, listOf(TmdbNetworks.FOX)),
        ch(Era.EIGHTIES, "80s_mtv", 809, "MTV", "MTV 80s", "1980s MTV youth culture & comedy.", Genre.COMEDY, setOf(Genre.COMEDY), ChannelMediaFormat.TV_ONLY, 0xFFD946EF, listOf(TmdbNetworks.MTV)),
        ch(Era.EIGHTIES, "80s_scifi", 810, "SFI", "80s Sci-Fi & Fantasy", "Star Trek: TNG, Quantum Leap, Knight Rider & 80s sci-fi.", Genre.SCIFI, setOf(Genre.SCIFI), ChannelMediaFormat.TV_ONLY, 0xFF06B6D4),
        ch(Era.EIGHTIES, "80s_tnt", 811, "TNT", "TNT 80s Action", "Die Hard, Indiana Jones, Predator, RoboCop & 80s VHS action.", Genre.ACTION, setOf(Genre.ACTION, Genre.MOVIES), ChannelMediaFormat.MOVIES_ONLY, 0xFFEF4444),
        ch(Era.EIGHTIES, "80s_cinemax", 812, "MAX", "Cinemax 80s Horror", "The Shining, The Thing, Nightmare on Elm Street & slashers.", Genre.HORROR, setOf(Genre.HORROR, Genre.MOVIES), ChannelMediaFormat.MOVIES_ONLY, 0xFF9333EA),
        ch(Era.EIGHTIES, "80s_hbo_mov", 813, "HBO", "HBO 80s Movies", "Back to the Future, Ghostbusters, E.T. & 80s cable movies.", Genre.MOVIES, setOf(Genre.MOVIES), ChannelMediaFormat.MOVIES_ONLY, 0xFF3B82F6),
        ch(Era.EIGHTIES, "80s_docs", 814, "DOC", "80s Docs & Science", "Cosmos & 1980s documentary specials.", Genre.DOCUMENTARY, setOf(Genre.DOCUMENTARY), ChannelMediaFormat.MIXED, 0xFF14B8A6)
    )

    private fun ninetiesChannels(): List<VirtualChannel> = listOf(
        ch(Era.NINETIES, "90s_nick", 901, "NICK", "Nickelodeon", "Rugrats, Hey Arnold!, SpongeBob, Doug, Kenan & Kel & SNICK.", Genre.KIDS, setOf(Genre.KIDS), ChannelMediaFormat.TV_ONLY, 0xFFF97316, listOf(TmdbNetworks.NICKELODEON)),
        ch(Era.NINETIES, "90s_cn", 902, "CN", "Cartoon Network", "Dexter's Lab, Powerpuff Girls, Johnny Bravo, Ed Edd n Eddy & Courage.", Genre.KIDS, setOf(Genre.KIDS), ChannelMediaFormat.TV_ONLY, 0xFF06B6D4, listOf(TmdbNetworks.CARTOON_NETWORK)),
        ch(Era.NINETIES, "90s_disney", 903, "DISN", "Disney Channel", "Recess, Gargoyles, Even Stevens & 90s Disney Channel.", Genre.KIDS, setOf(Genre.KIDS), ChannelMediaFormat.TV_ONLY, 0xFF38BDF8, listOf(TmdbNetworks.DISNEY_CHANNEL)),
        ch(Era.NINETIES, "90s_toonami", 904, "TNM", "Toonami", "Dragon Ball Z, Cowboy Bebop, Yu Yu Hakusho, Sailor Moon & Evangelion.", Genre.ANIME, setOf(Genre.ANIME), ChannelMediaFormat.TV_ONLY, 0xFFEC4899),
        ch(Era.NINETIES, "90s_anime_mov", 905, "GHIB", "90s Anime Cinema", "Princess Mononoke, Ghost in the Shell, Perfect Blue & 90s anime films.", Genre.ANIME, setOf(Genre.ANIME, Genre.MOVIES), ChannelMediaFormat.MOVIES_ONLY, 0xFFF472B6),
        ch(Era.NINETIES, "90s_nbc", 906, "NBC", "NBC Must-See TV", "Seinfeld, Friends, Frasier, Fresh Prince & 3rd Rock from the Sun.", Genre.COMEDY, setOf(Genre.COMEDY), ChannelMediaFormat.TV_ONLY, 0xFF22C55E, listOf(TmdbNetworks.NBC), listOf(35)),
        ch(Era.NINETIES, "90s_fox", 907, "FOX", "FOX 90s", "The X-Files, King of the Hill, Futurama, That '70s Show & 90s FOX.", Genre.COMEDY, setOf(Genre.COMEDY, Genre.SCIFI, Genre.DRAMA), ChannelMediaFormat.TV_ONLY, 0xFFEAB308, listOf(TmdbNetworks.FOX)),
        ch(Era.NINETIES, "90s_cc", 908, "CC", "Comedy Central", "South Park, The Daily Show & 90s Comedy Central originals.", Genre.COMEDY, setOf(Genre.COMEDY), ChannelMediaFormat.TV_ONLY, 0xFF10B981, listOf(TmdbNetworks.COMEDY_CENTRAL)),
        ch(Era.NINETIES, "90s_mtv", 909, "MTV", "MTV 90s", "Beavis and Butt-Head, Daria, Celebrity Deathmatch & 90s MTV.", Genre.COMEDY, setOf(Genre.COMEDY), ChannelMediaFormat.TV_ONLY, 0xFFD946EF, listOf(TmdbNetworks.MTV)),
        ch(Era.NINETIES, "90s_wb", 910, "WB", "The WB", "Buffy the Vampire Slayer, Charmed, Dawson's Creek & Angel.", Genre.DRAMA, setOf(Genre.DRAMA, Genre.SCIFI), ChannelMediaFormat.TV_ONLY, 0xFF8B5CF6, listOf(TmdbNetworks.THE_WB)),
        ch(Era.NINETIES, "90s_hbo", 911, "HBO", "HBO 90s", "The Sopranos, Oz, Sex and the City & 90s HBO originals.", Genre.DRAMA, setOf(Genre.DRAMA), ChannelMediaFormat.TV_ONLY, 0xFF6366F1, listOf(TmdbNetworks.HBO)),
        ch(Era.NINETIES, "90s_syfy", 912, "SCIFI", "Sci-Fi Channel", "Star Trek: DS9/Voyager, Stargate SG-1, Babylon 5 & Sliders.", Genre.SCIFI, setOf(Genre.SCIFI), ChannelMediaFormat.TV_ONLY, 0xFF0EA5E9),
        ch(Era.NINETIES, "90s_tnt", 913, "TNT", "TNT 90s Action", "The Matrix, Terminator 2, Jurassic Park, Speed & Heat.", Genre.ACTION, setOf(Genre.ACTION, Genre.MOVIES), ChannelMediaFormat.MOVIES_ONLY, 0xFFEF4444),
        ch(Era.NINETIES, "90s_cinemax", 914, "MAX", "Cinemax Frights", "Scream, Silence of the Lambs, Se7en & 90s late-night thrillers.", Genre.HORROR, setOf(Genre.HORROR, Genre.MOVIES), ChannelMediaFormat.MOVIES_ONLY, 0xFF9333EA),
        ch(Era.NINETIES, "90s_hbo_mov", 915, "MOV", "HBO 90s Cinema", "Pulp Fiction, Goodfellas, Shawshank, Fight Club & 90s blockbusters.", Genre.MOVIES, setOf(Genre.MOVIES), ChannelMediaFormat.MOVIES_ONLY, 0xFF3B82F6),
        ch(Era.NINETIES, "90s_docs", 916, "DISC", "Discovery 90s", "Classic 1990s documentaries, science & history.", Genre.DOCUMENTARY, setOf(Genre.DOCUMENTARY), ChannelMediaFormat.MIXED, 0xFF14B8A6)
    )

    private fun twoThousandsChannels(): List<VirtualChannel> = listOf(
        ch(Era.TWO_THOUSANDS, "00s_nick", 201, "NICK", "Nickelodeon (00s)", "Avatar: The Last Airbender, Drake & Josh, Fairly OddParents & Danny Phantom.", Genre.KIDS, setOf(Genre.KIDS), ChannelMediaFormat.TV_ONLY, 0xFFF97316, listOf(TmdbNetworks.NICKELODEON)),
        ch(Era.TWO_THOUSANDS, "00s_cn", 202, "CN", "Cartoon Network (00s)", "Samurai Jack, Teen Titans, Ben 10, Foster's Home & Clone Wars.", Genre.KIDS, setOf(Genre.KIDS), ChannelMediaFormat.TV_ONLY, 0xFF06B6D4, listOf(TmdbNetworks.CARTOON_NETWORK)),
        ch(Era.TWO_THOUSANDS, "00s_disney", 203, "DISN", "Disney Channel (00s)", "Phineas and Ferb, Kim Possible, Suite Life & Lizzie McGuire.", Genre.KIDS, setOf(Genre.KIDS), ChannelMediaFormat.TV_ONLY, 0xFF38BDF8, listOf(TmdbNetworks.DISNEY_CHANNEL)),
        ch(Era.TWO_THOUSANDS, "00s_as", 204, "[as]", "Adult Swim", "Aqua Teen, Venture Bros., Robot Chicken, The Boondocks & Metalocalypse.", Genre.COMEDY, setOf(Genre.COMEDY, Genre.ANIME), ChannelMediaFormat.TV_ONLY, 0xFFA855F7, listOf(TmdbNetworks.ADULT_SWIM)),
        ch(Era.TWO_THOUSANDS, "00s_anime", 205, "ANI", "00s Anime Block", "Death Note, Fullmetal Alchemist, Naruto, Bleach, Code Geass & FLCL.", Genre.ANIME, setOf(Genre.ANIME), ChannelMediaFormat.TV_ONLY, 0xFFEC4899),
        ch(Era.TWO_THOUSANDS, "00s_nbc", 206, "NBC", "NBC 00s Comedy", "The Office, 30 Rock, Parks & Rec, Scrubs & Community.", Genre.COMEDY, setOf(Genre.COMEDY), ChannelMediaFormat.TV_ONLY, 0xFF22C55E, listOf(TmdbNetworks.NBC), listOf(35)),
        ch(Era.TWO_THOUSANDS, "00s_cc", 207, "CC", "Comedy Central (00s)", "Chappelle's Show, Reno 911!, Colbert Report & Drawn Together.", Genre.COMEDY, setOf(Genre.COMEDY), ChannelMediaFormat.TV_ONLY, 0xFF10B981, listOf(TmdbNetworks.COMEDY_CENTRAL)),
        ch(Era.TWO_THOUSANDS, "00s_fox", 208, "FOX", "FOX 00s", "Arrested Development, Malcolm in the Middle, House, 24 & Firefly.", Genre.COMEDY, setOf(Genre.COMEDY, Genre.DRAMA), ChannelMediaFormat.TV_ONLY, 0xFFEAB308, listOf(TmdbNetworks.FOX)),
        ch(Era.TWO_THOUSANDS, "00s_hbo", 209, "HBO", "HBO Golden Age", "The Wire, Band of Brothers, Deadwood, Curb & Six Feet Under.", Genre.DRAMA, setOf(Genre.DRAMA), ChannelMediaFormat.TV_ONLY, 0xFF6366F1, listOf(TmdbNetworks.HBO)),
        ch(Era.TWO_THOUSANDS, "00s_amc_fx", 210, "AMC", "AMC & FX Cable", "Breaking Bad, Mad Men, The Shield, Sons of Anarchy & It's Always Sunny.", Genre.DRAMA, setOf(Genre.DRAMA, Genre.COMEDY), ChannelMediaFormat.TV_ONLY, 0xFFEF4444, listOf(TmdbNetworks.AMC, TmdbNetworks.FX)),
        ch(Era.TWO_THOUSANDS, "00s_syfy", 211, "SYFY", "Syfy (00s)", "Battlestar Galactica, Stargate Atlantis, Eureka & 00s sci-fi.", Genre.SCIFI, setOf(Genre.SCIFI), ChannelMediaFormat.TV_ONLY, 0xFF0EA5E9, listOf(TmdbNetworks.SYFY)),
        ch(Era.TWO_THOUSANDS, "00s_tnt", 212, "TNT", "TNT 00s Action", "The Dark Knight, Lord of the Rings, Gladiator & Bourne.", Genre.ACTION, setOf(Genre.ACTION, Genre.MOVIES), ChannelMediaFormat.MOVIES_ONLY, 0xFFF43F5E),
        ch(Era.TWO_THOUSANDS, "00s_horror", 213, "MAX", "00s After Dark Horror", "28 Days Later, Shaun of the Dead, The Ring & 00s horror.", Genre.HORROR, setOf(Genre.HORROR, Genre.MOVIES), ChannelMediaFormat.MOVIES_ONLY, 0xFF9333EA),
        ch(Era.TWO_THOUSANDS, "00s_hbo_mov", 214, "MOV", "HBO 00s Cinema", "Spirited Away, No Country for Old Men, WALL-E & 00s hits.", Genre.MOVIES, setOf(Genre.MOVIES), ChannelMediaFormat.MOVIES_ONLY, 0xFF3B82F6),
        ch(Era.TWO_THOUSANDS, "00s_comedy_mov", 215, "TBS", "TBS 00s Comedy Movies", "Superbad, Anchorman, Step Brothers & 00s comedy films.", Genre.COMEDY, setOf(Genre.COMEDY, Genre.MOVIES), ChannelMediaFormat.MOVIES_ONLY, 0xFF84CC16, tmdbMovieGenreOverride = listOf(35)),
        ch(Era.TWO_THOUSANDS, "00s_docs", 216, "DOC", "00s Planet & Docs", "Planet Earth & 2000s documentaries.", Genre.DOCUMENTARY, setOf(Genre.DOCUMENTARY), ChannelMediaFormat.MIXED, 0xFF14B8A6)
    )

    private fun twentyTensChannels(): List<VirtualChannel> = listOf(
        ch(Era.TWENTY_TENS, "10s_cn", 101, "CN", "Cartoon Network (10s)", "Adventure Time, Regular Show, Steven Universe, Gumball & Over the Garden Wall.", Genre.KIDS, setOf(Genre.KIDS), ChannelMediaFormat.TV_ONLY, 0xFF06B6D4, listOf(TmdbNetworks.CARTOON_NETWORK)),
        ch(Era.TWENTY_TENS, "10s_disney_nick", 102, "DISN", "Disney & Nick (10s)", "Gravity Falls, Legend of Korra, DuckTales & 10s kids animation.", Genre.KIDS, setOf(Genre.KIDS), ChannelMediaFormat.TV_ONLY, 0xFF38BDF8, listOf(TmdbNetworks.DISNEY_CHANNEL, TmdbNetworks.NICKELODEON)),
        ch(Era.TWENTY_TENS, "10s_as", 103, "[as]", "Adult Swim (10s)", "Rick and Morty, Eric Andre, Primal & 10s Adult Swim.", Genre.COMEDY, setOf(Genre.COMEDY), ChannelMediaFormat.TV_ONLY, 0xFFA855F7, listOf(TmdbNetworks.ADULT_SWIM)),
        ch(Era.TWENTY_TENS, "10s_anime", 104, "CR", "Crunchyroll 10s Anime", "Attack on Titan, Hunter x Hunter, One Punch Man, Steins;Gate & Demon Slayer.", Genre.ANIME, setOf(Genre.ANIME), ChannelMediaFormat.TV_ONLY, 0xFFEC4899),
        ch(Era.TWENTY_TENS, "10s_hbo", 105, "HBO", "HBO Prestige", "Game of Thrones, Chernobyl, True Detective, Succession, Silicon Valley & Barry.", Genre.DRAMA, setOf(Genre.DRAMA, Genre.COMEDY), ChannelMediaFormat.TV_ONLY, 0xFF6366F1, listOf(TmdbNetworks.HBO)),
        ch(Era.TWENTY_TENS, "10s_amc", 106, "AMC", "AMC (10s)", "Better Call Saul, The Walking Dead, Halt and Catch Fire.", Genre.DRAMA, setOf(Genre.DRAMA), ChannelMediaFormat.TV_ONLY, 0xFFEF4444, listOf(TmdbNetworks.AMC)),
        ch(Era.TWENTY_TENS, "10s_fx", 107, "FX", "FX (10s)", "Fargo, Atlanta, The Americans, Archer, Legion & What We Do in the Shadows.", Genre.DRAMA, setOf(Genre.DRAMA, Genre.COMEDY), ChannelMediaFormat.TV_ONLY, 0xFFF97316, listOf(TmdbNetworks.FX)),
        ch(Era.TWENTY_TENS, "10s_netflix", 108, "NFLX", "Netflix Originals (10s)", "Stranger Things, Black Mirror, Narcos, BoJack Horseman, Dark & Mindhunter.", Genre.DRAMA, setOf(Genre.DRAMA, Genre.SCIFI), ChannelMediaFormat.TV_ONLY, 0xFFDC2626, listOf(TmdbNetworks.NETFLIX)),
        ch(Era.TWENTY_TENS, "10s_nbc_fox", 109, "NBC", "NBC & FOX Comedy", "Brooklyn Nine-Nine, The Good Place, New Girl & Bob's Burgers.", Genre.COMEDY, setOf(Genre.COMEDY), ChannelMediaFormat.TV_ONLY, 0xFF22C55E, listOf(TmdbNetworks.NBC, TmdbNetworks.FOX), listOf(35)),
        ch(Era.TWENTY_TENS, "10s_scifi", 110, "SYFY", "10s Sci-Fi & Worlds", "The Expanse, Mr. Robot, The Mandalorian & 10s sci-fi TV.", Genre.SCIFI, setOf(Genre.SCIFI), ChannelMediaFormat.TV_ONLY, 0xFF0EA5E9),
        ch(Era.TWENTY_TENS, "10s_action", 111, "TNT", "10s Action Blockbusters", "Mad Max: Fury Road, John Wick, Inception & Interstellar.", Genre.ACTION, setOf(Genre.ACTION, Genre.MOVIES), ChannelMediaFormat.MOVIES_ONLY, 0xFFF43F5E),
        ch(Era.TWENTY_TENS, "10s_horror", 112, "A24", "10s Elevated Horror", "Get Out, Hereditary, Midsommar, It Follows & The Witch.", Genre.HORROR, setOf(Genre.HORROR, Genre.MOVIES), ChannelMediaFormat.MOVIES_ONLY, 0xFF9333EA),
        ch(Era.TWENTY_TENS, "10s_movies", 113, "MOV", "10s Feature Cinema", "Parasite, Whiplash, Spider-Verse & top 2010s cinema.", Genre.MOVIES, setOf(Genre.MOVIES), ChannelMediaFormat.MOVIES_ONLY, 0xFF3B82F6),
        ch(Era.TWENTY_TENS, "10s_docs", 114, "DOC", "10s Documentaries", "Acclaimed 2010s documentaries & docuseries.", Genre.DOCUMENTARY, setOf(Genre.DOCUMENTARY), ChannelMediaFormat.MIXED, 0xFF14B8A6)
    )

    private fun twentyTwentiesChannels(): List<VirtualChannel> = listOf(
        ch(Era.TWENTY_TWENTIES, "20s_kids", 221, "KIDS", "20s Kids & Family", "Bluey, The Owl House, Amphibia & 2020s animation.", Genre.KIDS, setOf(Genre.KIDS), ChannelMediaFormat.TV_ONLY, 0xFFF59E0B, listOf(TmdbNetworks.DISNEY_CHANNEL, TmdbNetworks.CARTOON_NETWORK, TmdbNetworks.NICKELODEON)),
        ch(Era.TWENTY_TWENTIES, "20s_anime", 222, "CR", "20s Simulcast Anime", "Jujutsu Kaisen, Frieren, Chainsaw Man, Spy x Family & Cyberpunk.", Genre.ANIME, setOf(Genre.ANIME), ChannelMediaFormat.TV_ONLY, 0xFFEC4899),
        ch(Era.TWENTY_TWENTIES, "20s_hbo", 223, "HBO", "HBO / Max (20s)", "The Last of Us, House of the Dragon, White Lotus & The Penguin.", Genre.DRAMA, setOf(Genre.DRAMA), ChannelMediaFormat.TV_ONLY, 0xFF6366F1, listOf(TmdbNetworks.HBO)),
        ch(Era.TWENTY_TWENTIES, "20s_apple", 224, "ATV+", "Apple TV+", "Severance, Ted Lasso, Silo, Slow Horses & For All Mankind.", Genre.DRAMA, setOf(Genre.DRAMA, Genre.SCIFI, Genre.COMEDY), ChannelMediaFormat.TV_ONLY, 0xFF94A3B8, listOf(TmdbNetworks.APPLE_TV)),
        ch(Era.TWENTY_TWENTIES, "20s_fx_hulu", 225, "FX", "FX & Hulu (20s)", "The Bear, Shōgun, Only Murders in the Building & Reservation Dogs.", Genre.DRAMA, setOf(Genre.DRAMA, Genre.COMEDY), ChannelMediaFormat.TV_ONLY, 0xFFF97316, listOf(TmdbNetworks.FX, TmdbNetworks.HULU)),
        ch(Era.TWENTY_TWENTIES, "20s_netflix", 226, "NFLX", "Netflix (20s)", "Squid Game, Arcane, Wednesday, Beef & 2020s Netflix hits.", Genre.DRAMA, setOf(Genre.DRAMA, Genre.SCIFI), ChannelMediaFormat.TV_ONLY, 0xFFDC2626, listOf(TmdbNetworks.NETFLIX)),
        ch(Era.TWENTY_TWENTIES, "20s_as", 227, "[as]", "Adult Swim (20s)", "Smiling Friends, Scavengers Reign & 2020s Adult Swim.", Genre.COMEDY, setOf(Genre.COMEDY), ChannelMediaFormat.TV_ONLY, 0xFFA855F7, listOf(TmdbNetworks.ADULT_SWIM)),
        ch(Era.TWENTY_TWENTIES, "20s_comedy", 228, "COM", "20s Comedy TV", "Abbott Elementary, Hacks, Shrinking & 2020s comedy hits.", Genre.COMEDY, setOf(Genre.COMEDY), ChannelMediaFormat.TV_ONLY, 0xFF22C55E),
        ch(Era.TWENTY_TWENTIES, "20s_scifi", 229, "SFI", "20s Sci-Fi Originals", "Andor, Fallout, 3 Body Problem & 2020s sci-fi series.", Genre.SCIFI, setOf(Genre.SCIFI), ChannelMediaFormat.TV_ONLY, 0xFF06B6D4),
        ch(Era.TWENTY_TWENTIES, "20s_action", 230, "ACT", "20s Action Cinema", "Dune, Top Gun: Maverick, Everything Everywhere & 20s action.", Genre.ACTION, setOf(Genre.ACTION, Genre.MOVIES), ChannelMediaFormat.MOVIES_ONLY, 0xFFEF4444),
        ch(Era.TWENTY_TWENTIES, "20s_horror", 231, "HOR", "20s Horror Vault", "Talk to Me, Barbarian, Nosferatu & modern horror.", Genre.HORROR, setOf(Genre.HORROR, Genre.MOVIES), ChannelMediaFormat.MOVIES_ONLY, 0xFF9333EA),
        ch(Era.TWENTY_TWENTIES, "20s_movies", 232, "MOV", "20s Cinema Showcase", "Oppenheimer, Across the Spider-Verse & top 2020s movies.", Genre.MOVIES, setOf(Genre.MOVIES), ChannelMediaFormat.MOVIES_ONLY, 0xFF3B82F6),
        ch(Era.TWENTY_TWENTIES, "20s_docs", 233, "DOC", "20s Documentaries", "2020s documentaries & nature specials.", Genre.DOCUMENTARY, setOf(Genre.DOCUMENTARY), ChannelMediaFormat.MIXED, 0xFF14B8A6)
    )

    private fun ch(
        era: Era,
        id: String,
        number: Int,
        callSign: String,
        name: String,
        description: String,
        primaryGenre: Genre,
        genres: Set<Genre>,
        mediaFormat: ChannelMediaFormat,
        accentHex: Long,
        tmdbNetworkIds: List<Int> = emptyList(),
        tmdbTvGenreOverride: List<Int>? = null,
        tmdbMovieGenreOverride: List<Int>? = null
    ): VirtualChannel {
        val logoSpec = TmdbNetworks.logoFor(tmdbNetworkIds, callSign)
        return VirtualChannel(
            id = id,
            number = number,
            callSign = callSign,
            name = name,
            description = description,
            era = era,
            primaryGenre = primaryGenre,
            genres = genres,
            mediaFormat = mediaFormat,
            accentHex = accentHex,
            tmdbNetworkIds = tmdbNetworkIds,
            tmdbTvGenreOverride = tmdbTvGenreOverride,
            tmdbMovieGenreOverride = tmdbMovieGenreOverride,
            logoUrl = logoSpec?.url,
            tintLogoWhite = logoSpec?.tintWhite ?: true
        )
    }

    fun allChannels(): List<VirtualChannel> = Era.entries.flatMap { channelsFor(it) }

    fun findById(id: String): VirtualChannel? = allChannels().firstOrNull { it.id == id }
}
