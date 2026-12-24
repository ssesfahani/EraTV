package com.eratv.shield

import com.eratv.shield.data.stremio.RawStremioStream
import com.eratv.shield.data.stremio.StreamSelector
import com.eratv.shield.model.AnimeAudioPreference
import com.eratv.shield.model.PreferredQuality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamSelectorTest {

    @Test
    fun `prioritizes cached TorBox streams matching preferred quality and skips non-http streams`() {
        val raw = listOf(
            RawStremioStream(
                url = null,
                name = "P2P Torrent",
                title = "1080p Magnet Only"
            ),
            RawStremioStream(
                url = "https://cdn.torbox.app/uncached-4k.mkv",
                name = "[TB download] 4K",
                title = "Movie 2160p HDR ⏳"
            ),
            RawStremioStream(
                url = "https://cdn.torbox.app/cached-720.mp4",
                name = "[TB+] 720p ⚡",
                title = "Movie 720p Instant"
            ),
            RawStremioStream(
                url = "https://cdn.torbox.app/cached-1080.mp4",
                name = "[TB+] 1080p ⚡",
                title = "Movie 1080p Cached"
            )
        )

        val ranked = StreamSelector.rankStreams(raw, PreferredQuality.FHD_1080)
        assertEquals(3, ranked.size)
        assertEquals("https://cdn.torbox.app/cached-1080.mp4", ranked[0].url)
        assertEquals("1080p", ranked[0].qualityLabel)
        assertTrue(ranked[0].isCached)
        assertEquals("https://cdn.torbox.app/cached-720.mp4", ranked[1].url)
    }

    @Test
    fun `prefers English and dual-audio streams over French-only releases`() {
        val raw = listOf(
            RawStremioStream(
                url = "https://cdn.torbox.app/dbgt-fr-1080.mkv",
                name = "[TB+] Torrentio\n1080p",
                title = "Dragon Ball GT S01E01 TRUEFRENCH 🇫🇷"
            ),
            RawStremioStream(
                url = "https://cdn.torbox.app/dbgt-dual-720.mkv",
                name = "[TB+] Torrentio\n720p",
                title = "Dragon Ball GT S01E01 Dual Audio 🇬🇧 / 🇯🇵"
            )
        )

        val ranked = StreamSelector.rankStreams(
            rawStreams = raw,
            preferredQuality = PreferredQuality.FHD_1080,
            isAnime = true,
            animeAudioPreference = AnimeAudioPreference.JAPANESE_SUB
        )
        assertEquals("https://cdn.torbox.app/dbgt-dual-720.mkv", ranked[0].url)
    }

    @Test
    fun `prefers clean native English RARBG release over Russian Rutracker multi-audio release`() {
        val raw = listOf(
            RawStremioStream(
                url = "https://cdn.torbox.app/batman-rutracker.mkv",
                name = "[TB+] Torrentio\n4k DV | HDR",
                title = "Бэтмен: Начало / Batman Begins [2005 UHD BDRemux 2160p] Dub + MVO + Original (Eng)\n👤 106 💾 72.05 GB ⚙️ Rutracker\n🇬🇧 / 🇷🇺 / 🇺🇦"
            ),
            RawStremioStream(
                url = "https://cdn.torbox.app/batman-multi.mkv",
                name = "[TB+] Torrentio\n4k HDR",
                title = "Batman Begins 2005 Bluray 2160p EN/FR/ES/DE\n👤 76 💾 8.72 GB ⚙️ 1337x\n🇬🇧 / 🇪🇸 / 🇫🇷 / 🇩🇪"
            ),
            RawStremioStream(
                url = "https://cdn.torbox.app/batman-rarbg.mkv",
                name = "[TB+] Torrentio\n4k HDR",
                title = "Batman.Begins.2005.2160p.UHD.BluRay.x265.10bit.HDR-TERMiNAL\n👤 57 💾 21.67 GB ⚙️ RARBG"
            )
        )

        val ranked = StreamSelector.rankStreams(
            rawStreams = raw,
            preferredQuality = PreferredQuality.FHD_1080,
            isAnime = false
        )
        assertEquals("https://cdn.torbox.app/batman-rarbg.mkv", ranked[0].url)
        assertEquals("https://cdn.torbox.app/batman-rutracker.mkv", ranked.last().url)
    }
}
