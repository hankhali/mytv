package io.github.hankhali.mytv.data.repo

import io.github.hankhali.mytv.data.QuranChannel
import io.github.hankhali.mytv.data.SearchText
import io.github.hankhali.mytv.data.AppError
import io.github.hankhali.mytv.data.api.EpgEntry
import io.github.hankhali.mytv.data.api.XtreamApi
import io.github.hankhali.mytv.data.db.BrokenStreamEntity
import io.github.hankhali.mytv.data.db.CacheDatabase
import io.github.hankhali.mytv.data.db.FavouriteDao
import io.github.hankhali.mytv.data.db.FavouriteEntity
import io.github.hankhali.mytv.data.db.LiveCategoryEntity
import io.github.hankhali.mytv.data.db.LiveStreamEntity
import io.github.hankhali.mytv.data.db.SyncCounts
import io.github.hankhali.mytv.data.db.SyncStateEntity
import io.github.hankhali.mytv.data.playlist.M3u
import io.github.hankhali.mytv.data.playlist.FreeChannel
import io.github.hankhali.mytv.data.playlist.FreeSources
import io.github.hankhali.mytv.data.playlist.PlaylistApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/** Category id that stands for "every channel". */
const val ALL_CATEGORIES = "__all__"

/** Category id that stands for "the channels I saved to Favourites". */
const val FAVOURITES = "__favourites__"

/**
 * Live TV data. Screens read the cache (fast) while [refresh] fetches from the server in the
 * background; the cache is never treated as final.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LiveRepository(
    private val api: XtreamApi,
    private val playlists: PlaylistApi,
    db: CacheDatabase,
    private val favourites: FavouriteDao,
) {
    private val dao = db.liveDao()
    private val syncDao = db.syncDao()
    private val refreshLock = Mutex()
    private val epgCache = ConcurrentHashMap<String, CachedEpg>()

    fun categories(profileId: Long): Flow<List<LiveCategoryEntity>> = dao.observeCategories(profileId)

    fun channels(profileId: Long, categoryId: String): Flow<List<LiveStreamEntity>> =
        if (categoryId == FAVOURITES) {
            // Saved channels are shown even if they failed recently: the viewer picked them on purpose.
            favourites.observeIds(profileId, FavouriteEntity.KIND_LIVE).flatMapLatest { ids ->
                if (ids.isEmpty()) {
                    flowOf(emptyList())
                } else {
                    dao.observeStreamsByIds(profileId, ids).map { inOrder(it, ids) }
                }
            }
        } else if (categoryId == ALL_CATEGORIES) {
            dao.observeAllStreams(profileId, brokenSince())
        } else {
            dao.observeStreams(profileId, categoryId, brokenSince())
        }

    suspend fun channelsOnce(profileId: Long, categoryId: String): List<LiveStreamEntity> =
        if (categoryId == FAVOURITES) {
            val ids = favourites.ids(profileId, FavouriteEntity.KIND_LIVE)
            if (ids.isEmpty()) emptyList() else inOrder(dao.streamsByIds(profileId, ids), ids)
        } else if (categoryId == ALL_CATEGORIES) {
            dao.allStreams(profileId, brokenSince())
        } else {
            dao.streams(profileId, categoryId, brokenSince())
        }

    /** Ids of the channels saved to Favourites. */
    fun favouriteIds(profileId: Long): Flow<Set<Long>> =
        favourites.observeIds(profileId, FavouriteEntity.KIND_LIVE).map { it.toSet() }

    /** Adds the channel to Favourites, or removes it if it was there. Returns true when it was added. */
    suspend fun toggleFavourite(profileId: Long, streamId: Long): Boolean {
        val kind = FavouriteEntity.KIND_LIVE
        return if (favourites.count(profileId, kind, streamId) > 0) {
            favourites.delete(profileId, kind, streamId)
            false
        } else {
            favourites.insert(FavouriteEntity(profileId, kind, streamId, System.currentTimeMillis()))
            true
        }
    }

    /** The login was removed: forget its Favourites too. */
    suspend fun forgetFavourites(profileId: Long) = favourites.deleteProfile(profileId)

    private fun inOrder(streams: List<LiveStreamEntity>, ids: List<Long>): List<LiveStreamEntity> {
        val byId = streams.associateBy { it.streamId }
        return ids.mapNotNull { byId[it] }
    }

    /** A free-list channel that didn't play: hide it for a few days (free links often die). */
    suspend fun markBroken(profileId: Long, streamId: Long) =
        dao.markBroken(BrokenStreamEntity(profileId, streamId, System.currentTimeMillis()))

    /** It played after all (for example after Retry): show it again. */
    suspend fun markWorking(profileId: Long, streamId: Long) = dao.unmarkBroken(profileId, streamId)

    private fun brokenSince() = System.currentTimeMillis() - BROKEN_HIDE_MS

    suspend fun channel(profileId: Long, streamId: Long): LiveStreamEntity? = dao.stream(profileId, streamId)

    /** The Quran channel to switch to when nobody's watching (the Saudi one if there is one), or null. */
    suspend fun findQuranChannel(profileId: Long): LiveStreamEntity? {
        val found = QuranChannel.lookups
            .flatMap { dao.search(profileId, SearchText.likePattern(it), brokenSince(), 200) }
            .distinctBy { it.streamId }
            .sortedBy { it.sortOrder }
        return QuranChannel.best(found) { it.name }
    }

    /** Channels whose name has every typed word, best matches first. */
    suspend fun search(profileId: Long, query: String, limit: Int = VodRepository.SEARCH_LIMIT): List<LiveStreamEntity> {
        val word = SearchText.lookupWord(query) ?: return emptyList()
        val candidates = dao.search(profileId, SearchText.likePattern(word), brokenSince(), VodRepository.SEARCH_CANDIDATES)
        return SearchText.filter(candidates, query, limit) { it.name }
    }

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

            if (active.profile.isPlaylist) {
                val counts = syncPlaylist(profileId, playlists.channels(active.profile.server))
                syncDao.set(SyncStateEntity(profileId, SECTION, System.currentTimeMillis()))
                return@withLock counts
            }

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

    /**
     * Saves free channels. Categories: the box's own country first, then [FreeSources.PINNED_GROUPS],
     * then A to Z. Each channel keeps all its links (one per line), best first.
     */
    suspend fun syncPlaylist(profileId: Long, channels: List<FreeChannel>): SyncCounts {
        val home = homeCountryNames()
        val pinned = FreeSources.PINNED_GROUPS.map { it.lowercase() }
        val groupNames = channels.map { it.group }.distinct().sortedWith(
            compareBy<String>(
                { if (it.lowercase() in home) 0 else 1 },
                { pinned.indexOf(it.lowercase()).let { i -> if (i < 0) Int.MAX_VALUE else i } },
                { it.lowercase() },
            ),
        )
        val streams = LinkedHashMap<Long, LiveStreamEntity>()
        channels.forEachIndexed { i, c ->
            val id = M3u.idFor(c.group, c.name)
            if (id !in streams) {
                streams[id] = LiveStreamEntity(
                    profileId = profileId,
                    streamId = id,
                    num = streams.size + 1,
                    name = c.name,
                    icon = c.logo,
                    categoryId = c.group,
                    epgChannelId = null,
                    added = null,
                    tvArchive = false,
                    sortOrder = i,
                    url = c.links.joinToString("\n"),
                )
            }
        }
        return dao.sync(
            profileId = profileId,
            categories = groupNames.mapIndexed { order, name -> LiveCategoryEntity(profileId, name, name, order) },
            streams = streams.values.toList(),
        )
    }

    /** Names lists may use for the country set in the box's time zone, lower case. Empty if unknown. */
    private fun homeCountryNames(): Set<String> {
        val region = if (android.os.Build.VERSION.SDK_INT >= 24) {
            runCatching { android.icu.util.TimeZone.getRegion(java.util.TimeZone.getDefault().id) }.getOrNull()
        } else {
            null
        }
        if (region.isNullOrEmpty() || region == "001") return emptySet()
        val english = java.util.Locale("", region).getDisplayCountry(java.util.Locale.ENGLISH)
        return buildSet {
            add(english.lowercase())
            add(region.lowercase())
            when (region) {
                "GB" -> add("uk")
                "US" -> add("usa")
                "AE" -> add("uae")
            }
        }
    }

    /** Now/next for one channel. Kept in memory for a few minutes only. Free lists have no guide. */
    suspend fun nowNext(active: ActiveProfile, streamId: Long): List<EpgEntry> {
        if (active.profile.isPlaylist) return emptyList()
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

    suspend fun markSynced(profileId: Long) =
        syncDao.set(SyncStateEntity(profileId, SECTION, System.currentTimeMillis()))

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
        const val BROKEN_HIDE_MS = 3 * 24 * 60 * 60_000L
    }
}
