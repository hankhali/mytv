package io.github.hankhali.mytv.data.repo

import io.github.hankhali.mytv.data.AppError
import io.github.hankhali.mytv.data.api.EpgEntry
import io.github.hankhali.mytv.data.api.XtreamApi
import io.github.hankhali.mytv.data.db.CacheDatabase
import io.github.hankhali.mytv.data.db.LiveCategoryEntity
import io.github.hankhali.mytv.data.db.LiveStreamEntity
import io.github.hankhali.mytv.data.db.SyncCounts
import io.github.hankhali.mytv.data.db.SyncStateEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/** Category id that stands for "every channel". */
const val ALL_CATEGORIES = "__all__"

/**
 * Live TV data. Screens read the cache (fast) while [refresh] fetches from the server in the
 * background; the cache is never treated as final.
 */
class LiveRepository(private val api: XtreamApi, db: CacheDatabase) {
    private val dao = db.liveDao()
    private val syncDao = db.syncDao()
    private val refreshLock = Mutex()
    private val epgCache = ConcurrentHashMap<String, CachedEpg>()

    fun categories(profileId: Long): Flow<List<LiveCategoryEntity>> = dao.observeCategories(profileId)

    fun channels(profileId: Long, categoryId: String): Flow<List<LiveStreamEntity>> =
        if (categoryId == ALL_CATEGORIES) dao.observeAllStreams(profileId) else dao.observeStreams(profileId, categoryId)

    suspend fun channelsOnce(profileId: Long, categoryId: String): List<LiveStreamEntity> =
        if (categoryId == ALL_CATEGORIES) dao.allStreams(profileId) else dao.streams(profileId, categoryId)

    suspend fun channel(profileId: Long, streamId: Long): LiveStreamEntity? = dao.stream(profileId, streamId)

    fun lastSync(profileId: Long): Flow<Long?> = syncDao.observe(profileId, SECTION)

    /**
     * Fetches categories and channels and makes the cache match: new ones added, changed ones
     * updated, deleted ones removed. Skipped only if a refresh finished less than [maxAgeMs] ago
     * (so two screens opening together don't download everything twice). [force] always fetches.
     *
     * If the server sends an empty list while we have channels saved, the saved list is kept
     * and an error is reported instead of wiping everything.
     */
    suspend fun refresh(
        active: ActiveProfile,
        force: Boolean = false,
        maxAgeMs: Long = MIN_GAP_MS,
    ): SyncCounts? = withContext(Dispatchers.IO) {
        refreshLock.withLock {
            val profileId = active.id
            val last = syncDao.get(profileId, SECTION)
            if (!force && last != null && System.currentTimeMillis() - last < maxAgeMs) return@withLock null

            val categories = api.liveCategories(active.credentials)
            val streams = api.liveStreams(active.credentials)
            if (streams.isEmpty() && dao.countStreams(profileId) > 0) throw AppError.EmptyList("channel")

            val counts = dao.sync(
                profileId = profileId,
                categories = categories.mapIndexed { i, c -> LiveCategoryEntity(profileId, c.id, c.name, i) },
                streams = streams.mapIndexed { i, s ->
                    LiveStreamEntity(
                        profileId = profileId,
                        streamId = s.streamId,
                        num = s.num,
                        name = s.name,
                        icon = s.icon,
                        categoryId = s.categoryId,
                        epgChannelId = s.epgChannelId,
                        added = s.added,
                        tvArchive = s.tvArchive,
                        sortOrder = i,
                    )
                },
            )
            syncDao.set(SyncStateEntity(profileId, SECTION, System.currentTimeMillis()))
            counts
        }
    }

    /** Now/next for one channel. Kept in memory for a few minutes only. */
    suspend fun nowNext(active: ActiveProfile, streamId: Long): List<EpgEntry> {
        val key = "${active.id}:$streamId"
        val now = System.currentTimeMillis()
        epgCache[key]?.let { cached ->
            val stillCurrent = cached.entries.firstOrNull()?.let { it.end > now } ?: true
            if (now - cached.fetchedAt < EPG_TTL_MS && stillCurrent) return cached.entries.filter { it.end > now }
        }
        val entries = api.shortEpg(active.credentials, streamId, limit = 4).filter { it.end > now }
        epgCache[key] = CachedEpg(now, entries)
        return entries
    }

    suspend fun clearProfile(profileId: Long) {
        dao.clearProfile(profileId)
        syncDao.clear(profileId)
        epgCache.keys.removeAll { it.startsWith("$profileId:") }
    }

    private class CachedEpg(val fetchedAt: Long, val entries: List<EpgEntry>)

    companion object {
        const val SECTION = "live"
        /** Refreshes closer together than this are merged into one. */
        const val MIN_GAP_MS = 10_000L
        /** Longest a live list is used without a refresh when the app comes back to the front. */
        const val MAX_AGE_MS = 60 * 60_000L
        const val EPG_TTL_MS = 5 * 60_000L
    }
}
