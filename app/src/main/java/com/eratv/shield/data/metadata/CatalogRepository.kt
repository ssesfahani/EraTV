package com.eratv.shield.data.metadata

import android.content.Context
import com.eratv.shield.model.MediaProgram
import com.eratv.shield.model.VirtualChannel
import com.eratv.shield.scheduler.ChannelSchedule
import com.eratv.shield.scheduler.DeterministicScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Coordinates TMDB (primary when key is set) and Cinemeta (automatic fallback),
 * persisting channel catalogs to disk so deterministic schedules remain instant and stable
 * across app restarts.
 */
class CatalogRepository(
    context: Context,
    private val tmdbClient: TmdbClient,
    private val cinemetaClient: CinemetaClient,
    private val json: Json = Json { ignoreUnknownKeys = true }
) {
    private val cacheDir: File = File(context.filesDir, "catalog_cache").apply { mkdirs() }
    private val scheduleCache = ConcurrentHashMap<String, ChannelSchedule>()
    private val channelLocks = ConcurrentHashMap<String, Mutex>()

    suspend fun getSchedule(
        channel: VirtualChannel,
        tmdbApiKey: String
    ): ChannelSchedule = withContext(Dispatchers.IO) {
        val sourceKey = if (tmdbApiKey.isNotBlank()) "tmdb_v2" else "cinemeta_v2"
        val cacheKey = "${sourceKey}_${channel.id}"

        scheduleCache[cacheKey]?.let { return@withContext it }

        val mutex = channelLocks.getOrPut(cacheKey) { Mutex() }
        mutex.withLock {
            scheduleCache[cacheKey]?.let { return@withLock it }

            val diskPrograms = readDiskCache(cacheKey)
            if (diskPrograms != null && diskPrograms.isNotEmpty()) {
                val schedule = DeterministicScheduler.buildSchedule(channel.id, diskPrograms)
                scheduleCache[cacheKey] = schedule
                return@withLock schedule
            }

            val fetched = if (tmdbApiKey.isNotBlank()) {
                val fromTmdb = runCatching {
                    tmdbClient.fetchProgramsForChannel(channel, tmdbApiKey)
                }.getOrDefault(emptyList())

                if (fromTmdb.isNotEmpty()) {
                    fromTmdb
                } else {
                    runCatching { cinemetaClient.fetchProgramsForChannel(channel) }.getOrDefault(emptyList())
                }
            } else {
                runCatching { cinemetaClient.fetchProgramsForChannel(channel) }.getOrDefault(emptyList())
            }

            if (fetched.isNotEmpty()) {
                writeDiskCache(cacheKey, fetched)
            }

            val schedule = DeterministicScheduler.buildSchedule(channel.id, fetched)
            if (!schedule.isEmpty) {
                scheduleCache[cacheKey] = schedule
            }
            schedule
        }
    }

    suspend fun clearCache() = withContext(Dispatchers.IO) {
        scheduleCache.clear()
        cacheDir.listFiles()?.forEach { it.delete() }
    }

    private fun readDiskCache(cacheKey: String): List<MediaProgram>? {
        val file = File(cacheDir, "$cacheKey.json")
        if (!file.exists()) return null
        return runCatching {
            json.decodeFromString<List<MediaProgram>>(file.readText())
        }.getOrNull()
    }

    private fun writeDiskCache(cacheKey: String, programs: List<MediaProgram>) {
        runCatching {
            val file = File(cacheDir, "$cacheKey.json")
            file.writeText(json.encodeToString(programs))
        }
    }
}
