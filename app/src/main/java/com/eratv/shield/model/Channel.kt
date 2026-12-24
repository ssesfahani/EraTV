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
    val accentHex: Long
) {
    fun matchesGenre(filter: Genre): Boolean {
        if (filter == Genre.ALL) return true
        if (filter == Genre.MOVIES) return mediaFormat == ChannelMediaFormat.MOVIES_ONLY || Genre.MOVIES in genres
        return filter == primaryGenre || filter in genres
    }
}

object ChannelDirectory {
    fun channelsFor(era: Era): List<VirtualChannel> {
        val base = era.channelBase
        val prefix = era.shortLabel

        val kidsName = when (era) {
            Era.SEVENTIES -> "70s Saturday Morning"
            Era.EIGHTIES -> "80s Cartoon Express"
            Era.NINETIES -> "90s Kids & Toons"
            Era.TWO_THOUSANDS -> "00s Cartoon Network"
            Era.TWENTY_TENS -> "10s Animation Station"
            Era.TWENTY_TWENTIES -> "20s Kids & Family"
        }

        val animeName = when (era) {
            Era.SEVENTIES -> "70s Classic Anime"
            Era.EIGHTIES -> "80s Retro OVA & Anime"
            Era.NINETIES -> "90s Toonami Anime"
            Era.TWO_THOUSANDS -> "00s Adult Swim Anime"
            Era.TWENTY_TENS -> "10s Shonen & Seinen"
            Era.TWENTY_TWENTIES -> "20s Simulcast Anime"
        }

        val comedyName = when (era) {
            Era.SEVENTIES -> "70s Prime Sitcoms"
            Era.EIGHTIES -> "80s Family Sitcoms"
            Era.NINETIES -> "90s Must-See Sitcoms"
            Era.TWO_THOUSANDS -> "00s Comedy Central"
            Era.TWENTY_TENS -> "10s Modern Comedy"
            Era.TWENTY_TWENTIES -> "20s Comedy TV"
        }

        val dramaName = when (era) {
            Era.SEVENTIES -> "70s Detective & Drama"
            Era.EIGHTIES -> "80s Primetime Drama"
            Era.NINETIES -> "90s Primetime Drama"
            Era.TWO_THOUSANDS -> "00s Golden Cable Drama"
            Era.TWENTY_TENS -> "10s Prestige Drama"
            Era.TWENTY_TWENTIES -> "20s Drama Series"
        }

        val scifiName = when (era) {
            Era.SEVENTIES -> "70s Space & Mystery"
            Era.EIGHTIES -> "80s Sci-Fi & Fantasy"
            Era.NINETIES -> "90s Sci-Fi Channel"
            Era.TWO_THOUSANDS -> "00s Syfy & Mystery"
            Era.TWENTY_TENS -> "10s Sci-Fi & Worlds"
            Era.TWENTY_TWENTIES -> "20s Sci-Fi Originals"
        }

        val actionName = when (era) {
            Era.SEVENTIES -> "70s Action & Grindhouse"
            Era.EIGHTIES -> "80s VHS Action"
            Era.NINETIES -> "90s Action & Adventure"
            Era.TWO_THOUSANDS -> "00s Action Cinema"
            Era.TWENTY_TENS -> "10s Action Blockbusters"
            Era.TWENTY_TWENTIES -> "20s Action Zone"
        }

        val horrorName = when (era) {
            Era.SEVENTIES -> "70s Midnight Terror"
            Era.EIGHTIES -> "80s Slasher & Frights"
            Era.NINETIES -> "90s Late Night Frights"
            Era.TWO_THOUSANDS -> "00s After Dark Horror"
            Era.TWENTY_TENS -> "10s Elevated Horror"
            Era.TWENTY_TWENTIES -> "20s Horror Vault"
        }

        val cinemaName = when (era) {
            Era.SEVENTIES -> "70s Classic Cinema"
            Era.EIGHTIES -> "80s Cable Movies"
            Era.NINETIES -> "90s Blockbuster Movies"
            Era.TWO_THOUSANDS -> "00s Box Office Hits"
            Era.TWENTY_TENS -> "10s Feature Films"
            Era.TWENTY_TWENTIES -> "20s Cinema Showcase"
        }

        val varietyName = when (era) {
            Era.SEVENTIES -> "70s Network Mix"
            Era.EIGHTIES -> "80s Superstation"
            Era.NINETIES -> "90s Variety & Classics"
            Era.TWO_THOUSANDS -> "00s Primetime Mix"
            Era.TWENTY_TENS -> "10s Best Of Mix"
            Era.TWENTY_TWENTIES -> "20s All-Access Mix"
        }

        return listOf(
            VirtualChannel(
                id = "${era.id}_kids",
                number = base + 1,
                callSign = "KID$prefix",
                name = kidsName,
                description = "Cartoons, kids series, and family favorites from the ${era.displayName}.",
                era = era,
                primaryGenre = Genre.KIDS,
                genres = setOf(Genre.KIDS),
                mediaFormat = ChannelMediaFormat.TV_ONLY,
                accentHex = 0xFFF59E0B
            ),
            VirtualChannel(
                id = "${era.id}_anime",
                number = base + 2,
                callSign = "ANI$prefix",
                name = animeName,
                description = "Iconic Japanese anime series and films from the ${era.displayName}.",
                era = era,
                primaryGenre = Genre.ANIME,
                genres = setOf(Genre.ANIME),
                mediaFormat = ChannelMediaFormat.MIXED,
                accentHex = 0xFFEC4899
            ),
            VirtualChannel(
                id = "${era.id}_comedy",
                number = base + 3,
                callSign = "COM$prefix",
                name = comedyName,
                description = "Non-stop sitcoms and comedy series from the ${era.displayName}.",
                era = era,
                primaryGenre = Genre.COMEDY,
                genres = setOf(Genre.COMEDY),
                mediaFormat = ChannelMediaFormat.TV_ONLY,
                accentHex = 0xFF22C55E
            ),
            VirtualChannel(
                id = "${era.id}_drama",
                number = base + 4,
                callSign = "DRM$prefix",
                name = dramaName,
                description = "Gripping dramas and crime series from the ${era.displayName}.",
                era = era,
                primaryGenre = Genre.DRAMA,
                genres = setOf(Genre.DRAMA),
                mediaFormat = ChannelMediaFormat.TV_ONLY,
                accentHex = 0xFF6366F1
            ),
            VirtualChannel(
                id = "${era.id}_scifi",
                number = base + 5,
                callSign = "SFI$prefix",
                name = scifiName,
                description = "Sci-Fi, fantasy, and mystery television from the ${era.displayName}.",
                era = era,
                primaryGenre = Genre.SCIFI,
                genres = setOf(Genre.SCIFI),
                mediaFormat = ChannelMediaFormat.TV_ONLY,
                accentHex = 0xFF06B6D4
            ),
            VirtualChannel(
                id = "${era.id}_action",
                number = base + 6,
                callSign = "ACT$prefix",
                name = actionName,
                description = "High-octane action movies and adventure series from the ${era.displayName}.",
                era = era,
                primaryGenre = Genre.ACTION,
                genres = setOf(Genre.ACTION, Genre.MOVIES),
                mediaFormat = ChannelMediaFormat.MIXED,
                accentHex = 0xFFEF4444
            ),
            VirtualChannel(
                id = "${era.id}_horror",
                number = base + 7,
                callSign = "HOR$prefix",
                name = horrorName,
                description = "Cult horror, suspense, and thrillers from the ${era.displayName}.",
                era = era,
                primaryGenre = Genre.HORROR,
                genres = setOf(Genre.HORROR, Genre.MOVIES),
                mediaFormat = ChannelMediaFormat.MOVIES_ONLY,
                accentHex = 0xFF9333EA
            ),
            VirtualChannel(
                id = "${era.id}_movies",
                number = base + 8,
                callSign = "MOV$prefix",
                name = cinemaName,
                description = "24/7 feature films and blockbusters from the ${era.displayName}.",
                era = era,
                primaryGenre = Genre.MOVIES,
                genres = setOf(Genre.MOVIES),
                mediaFormat = ChannelMediaFormat.MOVIES_ONLY,
                accentHex = 0xFF3B82F6
            ),
            VirtualChannel(
                id = "${era.id}_variety",
                number = base + 9,
                callSign = "MIX$prefix",
                name = varietyName,
                description = "A curated blend of the ${era.displayName}'s biggest TV shows and movies.",
                era = era,
                primaryGenre = Genre.ALL,
                genres = setOf(Genre.ALL, Genre.COMEDY, Genre.DRAMA, Genre.MOVIES),
                mediaFormat = ChannelMediaFormat.MIXED,
                accentHex = 0xFF14B8A6
            )
        )
    }

    fun allChannels(): List<VirtualChannel> = Era.entries.flatMap { channelsFor(it) }

    fun findById(id: String): VirtualChannel? = allChannels().firstOrNull { it.id == id }
}
