package com.eratv.shield.scheduler

import com.eratv.shield.model.MediaProgram
import com.eratv.shield.model.ScheduledProgram

/**
 * Deterministic 24/7 virtual broadcast scheduler.
 *
 * Anchors every virtual channel to a fixed UTC epoch (2020-01-01T00:00:00Z) and uses a
 * platform-independent FNV-1a 64-bit seed + SplitMix64 PRNG to generate an identical
 * broadcast cycle on every launch and device.
 */
object DeterministicScheduler {

    /** 2020-01-01T00:00:00Z in epoch milliseconds. */
    const val BROADCAST_EPOCH_MS: Long = 1_577_836_800_000L

    private const val MIN_DURATION_MS: Long = 60_000L

    fun buildSchedule(channelId: String, rawPrograms: List<MediaProgram>): ChannelSchedule {
        val canonical = rawPrograms
            .distinctBy { it.id }
            .sortedWith(compareBy<MediaProgram> { it.id }.thenBy { it.year }.thenBy { it.title })

        if (canonical.isEmpty()) {
            return ChannelSchedule(
                channelId = channelId,
                orderedPrograms = emptyList(),
                prefixOffsetsMs = LongArray(0),
                totalCycleDurationMs = 0L
            )
        }

        val shuffled = deterministicShuffle(canonical, seed = fnv1a64("eratv:v1:$channelId"))
        val deClumped = reduceAdjacentSameTitle(shuffled)

        val prefix = LongArray(deClumped.size)
        var runningOffset = 0L
        for (i in deClumped.indices) {
            prefix[i] = runningOffset
            runningOffset += deClumped[i].durationMs.coerceAtLeast(MIN_DURATION_MS)
        }

        return ChannelSchedule(
            channelId = channelId,
            orderedPrograms = deClumped,
            prefixOffsetsMs = prefix,
            totalCycleDurationMs = runningOffset
        )
    }

    internal fun fnv1a64(text: String): Long {
        var hash = -3750763034362895579L // 0xcbf29ce484222325UL
        val prime = 1099511628211L       // 0x100000001b3UL
        for (b in text.encodeToByteArray()) {
            hash = hash xor (b.toLong() and 0xFFL)
            hash *= prime
        }
        return hash
    }

    private fun <T> deterministicShuffle(items: List<T>, seed: Long): MutableList<T> {
        val list = items.toMutableList()
        val rng = SplitMix64(seed)
        for (i in list.lastIndex downTo 1) {
            val j = rng.nextInt(i + 1)
            val tmp = list[i]
            list[i] = list[j]
            list[j] = tmp
        }
        return list
    }

    /**
     * Deterministic single-pass swap to avoid airing back-to-back episodes of the exact same
     * show when another title is available ahead in the playlist.
     */
    private fun reduceAdjacentSameTitle(list: MutableList<MediaProgram>): List<MediaProgram> {
        if (list.size < 3) return list
        for (i in 1 until list.size) {
            if (list[i].title == list[i - 1].title) {
                var swapIdx = -1
                for (j in (i + 1) until list.size) {
                    if (list[j].title != list[i - 1].title) {
                        swapIdx = j
                        break
                    }
                }
                if (swapIdx != -1) {
                    val tmp = list[i]
                    list[i] = list[swapIdx]
                    list[swapIdx] = tmp
                }
            }
        }
        return list
    }

    private class SplitMix64(private var state: Long) {
        fun nextLong(): Long {
            state += -7046029254386353131L // 0x9e3779b97f4a7c15UL
            var z = state
            z = (z xor (z ushr 30)) * -4658895280553007687L
            z = (z xor (z ushr 27)) * -7723592293110705685L
            return z xor (z ushr 31)
        }

        fun nextInt(bound: Int): Int {
            require(bound > 0)
            val unsigned = nextLong() ushr 1
            return (unsigned % bound.toLong()).toInt()
        }
    }
}

class ChannelSchedule(
    val channelId: String,
    val orderedPrograms: List<MediaProgram>,
    private val prefixOffsetsMs: LongArray,
    val totalCycleDurationMs: Long
) {
    val isEmpty: Boolean
        get() = orderedPrograms.isEmpty() || totalCycleDurationMs <= 0L

    fun nowPlaying(nowMs: Long): ScheduledProgram? {
        if (isEmpty) return null
        val (index, startMs, endMs) = locateSlot(nowMs)
        return ScheduledProgram(
            channelId = channelId,
            program = orderedPrograms[index],
            startTimeMs = startMs,
            endTimeMs = endMs
        )
    }

    fun upNext(nowMs: Long, count: Int = 5): List<ScheduledProgram> {
        if (isEmpty || count <= 0) return emptyList()
        val (currentIdx, _, currentEndMs) = locateSlot(nowMs)
        val result = ArrayList<ScheduledProgram>(count)
        var cursorIdx = currentIdx
        var cursorStartMs = currentEndMs
        repeat(count) {
            cursorIdx = (cursorIdx + 1) % orderedPrograms.size
            val program = orderedPrograms[cursorIdx]
            val dur = program.durationMs.coerceAtLeast(60_000L)
            val endMs = cursorStartMs + dur
            result.add(
                ScheduledProgram(
                    channelId = channelId,
                    program = program,
                    startTimeMs = cursorStartMs,
                    endTimeMs = endMs
                )
            )
            cursorStartMs = endMs
        }
        return result
    }

    /**
     * Returns all broadcast slots that overlap [windowStartMs, windowEndMs) in chronological order.
     */
    fun window(windowStartMs: Long, windowEndMs: Long): List<ScheduledProgram> {
        if (isEmpty || windowEndMs <= windowStartMs) return emptyList()
        val (startIdx, firstStartMs, firstEndMs) = locateSlot(windowStartMs)
        val slots = mutableListOf<ScheduledProgram>()
        var idx = startIdx
        var slotStart = firstStartMs
        var slotEnd = firstEndMs

        var guard = 0
        while (slotStart < windowEndMs && guard < 200) {
            slots.add(
                ScheduledProgram(
                    channelId = channelId,
                    program = orderedPrograms[idx],
                    startTimeMs = slotStart,
                    endTimeMs = slotEnd
                )
            )
            idx = (idx + 1) % orderedPrograms.size
            slotStart = slotEnd
            slotEnd = slotStart + orderedPrograms[idx].durationMs.coerceAtLeast(60_000L)
            guard++
        }
        return slots
    }

    private fun locateSlot(timestampMs: Long): Triple<Int, Long, Long> {
        val elapsed = timestampMs - DeterministicScheduler.BROADCAST_EPOCH_MS
        val cyclePos = Math.floorMod(elapsed, totalCycleDurationMs)
        val idx = findSlotIndex(cyclePos)
        val offsetInSlot = cyclePos - prefixOffsetsMs[idx]
        val slotStart = timestampMs - offsetInSlot
        val slotDuration = orderedPrograms[idx].durationMs.coerceAtLeast(60_000L)
        return Triple(idx, slotStart, slotStart + slotDuration)
    }

    private fun findSlotIndex(cyclePosMs: Long): Int {
        var lo = 0
        var hi = prefixOffsetsMs.lastIndex
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (prefixOffsetsMs[mid] <= cyclePosMs) {
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        return hi.coerceIn(0, orderedPrograms.lastIndex)
    }
}
