package com.eratv.shield

import com.eratv.shield.model.MediaProgram
import com.eratv.shield.model.MediaType
import com.eratv.shield.scheduler.DeterministicScheduler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeterministicSchedulerTest {

    private fun samplePrograms(): List<MediaProgram> = listOf(
        MediaProgram(
            id = "series:tt0098904:4:11",
            imdbId = "tt0098904",
            mediaType = MediaType.SERIES_EPISODE,
            title = "Seinfeld",
            episodeTitle = "The Contest",
            season = 4,
            episode = 11,
            year = 1992,
            durationMs = 22 * 60_000L
        ),
        MediaProgram(
            id = "series:tt0108778:1:1",
            imdbId = "tt0108778",
            mediaType = MediaType.SERIES_EPISODE,
            title = "Friends",
            episodeTitle = "The Pilot",
            season = 1,
            episode = 1,
            year = 1994,
            durationMs = 23 * 60_000L
        ),
        MediaProgram(
            id = "series:tt0096697:4:12",
            imdbId = "tt0096697",
            mediaType = MediaType.SERIES_EPISODE,
            title = "The Simpsons",
            episodeTitle = "Marge vs. the Monorail",
            season = 4,
            episode = 12,
            year = 1993,
            durationMs = 22 * 60_000L
        ),
        MediaProgram(
            id = "series:tt0098800:1:1",
            imdbId = "tt0098800",
            mediaType = MediaType.SERIES_EPISODE,
            title = "The Fresh Prince of Bel-Air",
            episodeTitle = "The Fresh Prince Project",
            season = 1,
            episode = 1,
            year = 1990,
            durationMs = 24 * 60_000L
        )
    )

    @Test
    fun `schedule is identical regardless of input list order`() {
        val original = samplePrograms()
        val reversed = original.reversed()

        val schedA = DeterministicScheduler.buildSchedule("1990s_comedy", original)
        val schedB = DeterministicScheduler.buildSchedule("1990s_comedy", reversed)

        assertEquals(
            schedA.orderedPrograms.map { it.id },
            schedB.orderedPrograms.map { it.id }
        )

        val probeTime = DeterministicScheduler.BROADCAST_EPOCH_MS + 123_456_789L
        val slotA = schedA.nowPlaying(probeTime)
        val slotB = schedB.nowPlaying(probeTime)

        assertNotNull(slotA)
        assertEquals(slotA, slotB)
        assertEquals(slotA!!.seekPositionMs(probeTime), slotB!!.seekPositionMs(probeTime))
    }

    @Test
    fun `window slots are contiguous with zero gaps across cycle wrap`() {
        val sched = DeterministicScheduler.buildSchedule("1990s_comedy", samplePrograms())
        val start = DeterministicScheduler.BROADCAST_EPOCH_MS + 5_000_000L
        val end = start + (3 * 60 * 60 * 1_000L) // 3 hours > total cycle length

        val slots = sched.window(start, end)
        assertTrue(slots.size >= 4)
        assertTrue(slots.first().startTimeMs <= start)
        assertTrue(slots.last().endTimeMs >= end)

        for (i in 1 until slots.size) {
            assertEquals(slots[i - 1].endTimeMs, slots[i].startTimeMs)
        }
    }

    @Test
    fun `upNext starts immediately when nowPlaying ends`() {
        val sched = DeterministicScheduler.buildSchedule("1990s_comedy", samplePrograms())
        val now = DeterministicScheduler.BROADCAST_EPOCH_MS + 9_999_000L

        val live = sched.nowPlaying(now)!!
        val next = sched.upNext(now, count = 3)

        assertEquals(3, next.size)
        assertEquals(live.endTimeMs, next[0].startTimeMs)
        assertEquals(next[0].endTimeMs, next[1].startTimeMs)
        assertEquals(next[1].endTimeMs, next[2].startTimeMs)
    }
}
