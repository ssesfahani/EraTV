package com.eratv.shield.model

import kotlinx.serialization.Serializable

@Serializable
enum class Era(
    val id: String,
    val shortLabel: String,
    val displayName: String,
    val startYear: Int,
    val endYear: Int,
    val channelBase: Int,
    val accentHex: Long,
    val tagline: String
) {
    SEVENTIES(
        id = "1970s",
        shortLabel = "70s",
        displayName = "1970s",
        startYear = 1970,
        endYear = 1979,
        channelBase = 700,
        accentHex = 0xFFD97706,
        tagline = "Groovy Classics & New Hollywood"
    ),
    EIGHTIES(
        id = "1980s",
        shortLabel = "80s",
        displayName = "1980s",
        startYear = 1980,
        endYear = 1989,
        channelBase = 800,
        accentHex = 0xFFEC4899,
        tagline = "Neon Cable & VHS Legends"
    ),
    NINETIES(
        id = "1990s",
        shortLabel = "90s",
        displayName = "1990s",
        startYear = 1990,
        endYear = 1999,
        channelBase = 900,
        accentHex = 0xFF06B6D4,
        tagline = "Must-See TV & Golden Age Toons"
    ),
    TWO_THOUSANDS(
        id = "2000s",
        shortLabel = "00s",
        displayName = "2000s",
        startYear = 2000,
        endYear = 2009,
        channelBase = 200,
        accentHex = 0xFF8B5CF6,
        tagline = "DVD Era & Early Prestige TV"
    ),
    TWENTY_TENS(
        id = "2010s",
        shortLabel = "10s",
        displayName = "2010s",
        startYear = 2010,
        endYear = 2019,
        channelBase = 100,
        accentHex = 0xFF10B981,
        tagline = "Peak TV & Modern Blockbusters"
    ),
    TWENTY_TWENTIES(
        id = "2020s",
        shortLabel = "20s",
        displayName = "2020s",
        startYear = 2020,
        endYear = 2029,
        channelBase = 220,
        accentHex = 0xFF3B82F6,
        tagline = "Contemporary Hits & Originals"
    );

    fun containsYear(year: Int): Boolean = year in startYear..endYear

    companion object {
        fun fromId(id: String?): Era = entries.firstOrNull { it.id == id } ?: NINETIES
    }
}
