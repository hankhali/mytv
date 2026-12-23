package io.github.hankhali.mytv.data.repo

import io.github.hankhali.mytv.data.AppError
import io.github.hankhali.mytv.data.SearchText
import io.github.hankhali.mytv.data.api.MovieInfo
import io.github.hankhali.mytv.data.api.SeriesInfo
import io.github.hankhali.mytv.data.api.XtreamApi
import io.github.hankhali.mytv.data.db.CacheDatabase
import io.github.hankhali.mytv.data.db.FavouriteDao
import io.github.hankhali.mytv.data.db.FavouriteEntity
import io.github.hankhali.mytv.data.db.MediaCategoryEntity
import io.github.hankhali.mytv.data.db.MediaItemEntity
import io.github.hankhali.mytv.data.db.ProgressDao
import io.github.hankhali.mytv.data.db.SyncCounts
import io.github.hankhali.mytv.data.db.SyncStateEntity
import io.github.hankhali.mytv.data.db.WatchProgressEntity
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

/** Category id for "newest first": recently added movies, or shows that recently got new episodes. */
const val RECENT = "__recent__"

/** Category id for movies or shows started but not finished. */
const val CONTINUE = "__continue__"

/** Movies or Series. [key] is stored in the cache and sync tables. */
enum class Section(val key: String, val favouriteKind: String) {
    MOVIES("movies", FavouriteEntity.KIND_MOVIE),
    SERIES("series", FavouriteEntity.KIND_SERIES),
}

/**
 * Movies and Series. Lists come from the cache so screens open at once, while [refresh] brings
 * them up to date. Series are refreshed every time the section opens, and a show's episodes are
 * always fetched fresh when the show opens, so new episodes show up straight away.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class VodRepository(
    private val api: XtreamApi,
    db: CacheDatabase,
    private val favourites: FavouriteDao,
    private val progress: ProgressDao,
) {
    private val dao = db.mediaDao()
    private val syncDao = db.syncDao()
    private val locks = Section.entries.associateWith { Mutex() }
    private val movieInfoCache = ConcurrentHashMap<String, MovieInfo>()
    private val seriesInfoCache = ConcurrentHashMap<String, SeriesInfo>()

    fun categories(profileId: Long, section: Section): Flow<List<MediaCategoryEntity>> =
        dao.observeCategories(profileId, section.key)

    fun items(profileId: Long, section: Section, categoryId: String): Flow<List<MediaItemEntity>> = when (categoryId) {
        FAVOURITES -> favourites.observeIds(profileId, section.favouriteKind).flatMapLatest { ids ->
            if (ids.isEmpty()) {
                flowOf(emptyList())
            } else {
                // Newest favourite first.
                dao.observeByIds(profileId, section.key, ids).map { list ->
                    val byId = list.associateBy { it.itemId }
                    ids.asReversed().mapNotNull { byId[it] }
                }
            }
        }
        CONTINUE -> continueIds(profileId, section).flatMapLatest { ids ->
            if (ids.isEmpty()) {
                flowOf(emptyList())
            } else {
                dao.observeByIds(profileId, section.key, ids).map { list ->
                    val byId = list.associateBy { it.itemId }
                    ids.mapNotNull { byId[it] }
                }
            }
        }
        RECENT -> dao.observeRecent(profileId, section.key, RECENT_LIMIT)
        ALL_CATEGORIES -> dao.observeAll(profileId, section.key)
        else -> dao.observeItems(profileId, section.key, categoryId)
    }

    fun recent(profileId: Long, section: Section, limit: Int): Flow<List<MediaItemEntity>> =
        dao.observeRecent(profileId, section.key, limit)

    fun item(profileId: Long, section: Section, itemId: Long): Flow<MediaItemEntity?> =
        dao.observeItem(profileId, section.key, itemId)

    suspend fun itemOnce(profileId: Long, section: Section, itemId: Long): MediaItemEntity? =
        dao.item(profileId, section.key, itemId)

    fun lastSync(profileId: Long, section: Section): Flow<Long?> = syncDao.observe(profileId, section.key)

    fun favouriteIds(profileId: Long, section: Section): Flow<Set<Long>> =
        favourites.observeIds(profileId, section.favouriteKind).map { it.toSet() }

    /** Adds to Favourites, or removes if it was there. True when added. */
    suspend fun toggleFavourite(profileId: Long, section: Section, itemId: Long): Boolean {
        val kind = section.favouriteKind
        return if (favourites.count(profileId, kind, itemId) > 0) {
            favourites.delete(profileId, kind, itemId)
            false
        } else {
            favourites.insert(FavouriteEntity(profileId, kind, itemId, System.currentTimeMillis()))
            true
        }
    }

    /**
     * Fetches the section's categories and list and makes the cache match. Skipped if a refresh
     * finished less than [maxAgeMs] ago, unless [force]. Free channel lists have no movies or series.
     */
    suspend fun refresh(
        active: ActiveProfile,
        section: Section,
        force: Boolean = false,
        maxAgeMs: Long = LiveRepository.MIN_GAP_MS,
    ): SyncCounts? = withContext(Dispatchers.IO) {
        if (active.profile.isPlaylist) return@withContext null
        locks.getValue(section).withLock {
            val profileId = active.id
            val last = syncDao.get(profileId, section.key)
            if (!force && last != null && System.currentTimeMillis() - last < maxAgeMs) return@withLock null

            val c = active.credentials
            val (categories, items) = when (section) {
                Section.MOVIES -> {
                    val cats = api.vodCategories(c)
                    val list = api.vodStreams(c).mapIndexed { i, m ->
                        MediaItemEntity(
                            profileId = profileId,
                            section = section.key,
                            itemId = m.streamId,
                            name = m.name,
                            poster = m.poster,
                            categoryId = m.categoryId,
                            rating = m.rating,
                            added = m.added,
                            extension = m.extension,
                            plot = null,
                            genre = null,
                            year = yearFromName(m.name),
                            sortOrder = i,
                        )
                    }
                    cats to list
                }
                Section.SERIES -> {
                    val cats = api.seriesCategories(c)
                    val list = api.series(c).mapIndexed { i, s ->
                        MediaItemEntity(
                            profileId = profileId,
                            section = section.key,
                            itemId = s.seriesId,
                            name = s.name,
                            poster = s.cover,
                            categoryId = s.categoryId,
                            rating = s.rating,
                            added = s.lastModified,
                            extension = null,
                            plot = s.plot,
                            genre = s.genre,
                            year = s.year,
                            sortOrder = i,
                        )
                    }
                    cats to list
                }
            }
            if (items.isEmpty() && dao.count(profileId, section.key) > 0) {
                throw AppError.EmptyList(if (section == Section.MOVIES) "movie" else "series")
            }
            val counts = dao.sync(
                profileId = profileId,
                section = section.key,
                categories = categories.mapIndexed { i, cat -> MediaCategoryEntity(profileId, section.key, cat.id, cat.name, i) },
                items = items,
            )
            syncDao.set(SyncStateEntity(profileId, section.key, System.currentTimeMillis()))
            counts
        }
    }

    /** Details for a movie. Kept in memory once loaded; they rarely change. */
    suspend fun movieInfo(active: ActiveProfile, streamId: Long): MovieInfo {
        val key = "${active.id}:$streamId"
        movieInfoCache[key]?.let { return it }
        return api.movieInfo(active.credentials, streamId).also { movieInfoCache[key] = it }
    }

    /** The last episode list we loaded for this show, to show at once while it is fetched again. */
    fun cachedSeriesInfo(profileId: Long, seriesId: Long): SeriesInfo? = seriesInfoCache["$profileId:$seriesId"]

    /** Always asks the server, so new episodes appear as soon as the provider adds them. */
    suspend fun seriesInfo(active: ActiveProfile, seriesId: Long): SeriesInfo =
        api.seriesInfo(active.credentials, seriesId).also { seriesInfoCache["${active.id}:$seriesId"] = it }

    fun progress(profileId: Long, kind: String, itemId: Long): Flow<WatchProgressEntity?> =
        progress.observe(profileId, kind, itemId)

    suspend fun progressOnce(profileId: Long, kind: String, itemId: Long): WatchProgressEntity? =
        progress.get(profileId, kind, itemId)

    fun seriesProgress(profileId: Long, seriesId: Long): Flow<List<WatchProgressEntity>> =
        progress.observeSeries(profileId, seriesId)

    suspend fun saveProgress(item: WatchProgressEntity) = progress.upsert(item)

    suspend fun clearProgress(profileId: Long, kind: String, itemId: Long) = progress.delete(profileId, kind, itemId)

    /**
     * What to carry on with, newest first: movies started but not finished, and for each show the
     * episode watched last (when it was finished, the show page offers the next one).
     */
    fun continueWatching(profileId: Long): Flow<List<WatchProgressEntity>> =
        progress.observeRecent(profileId).map { all ->
            val seenShows = HashSet<Long>()
            all.filter { p ->
                if (p.seriesId != null) {
                    seenShows.add(p.seriesId) && (p.finished || p.positionMs >= MIN_RESUME_MS)
                } else {
                    !p.finished && p.positionMs >= MIN_RESUME_MS
                }
            }.take(CONTINUE_LIMIT)
        }

    /** Ids (movie ids, or show ids for Series) of things being watched, most recent first. */
    private fun continueIds(profileId: Long, section: Section): Flow<List<Long>> =
        continueWatching(profileId).map { list ->
            list.mapNotNull { p ->
                when (section) {
                    Section.MOVIES -> p.itemId.takeIf { p.kind == WatchProgressEntity.KIND_MOVIE }
                    Section.SERIES -> p.seriesId.takeIf { p.kind == WatchProgressEntity.KIND_EPISODE }
                }
            }.distinct()
        }

    /** How far into each movie (or each show's current episode) the viewer is, for progress bars on posters. */
    fun progressByItem(profileId: Long, section: Section): Flow<Map<Long, Float>> =
        continueWatching(profileId).map { list ->
            list.mapNotNull { p ->
                when (section) {
                    Section.MOVIES -> if (p.kind == WatchProgressEntity.KIND_MOVIE) p.itemId to p.fraction else null
                    Section.SERIES -> if (p.finished) null else p.seriesId?.let { it to p.fraction }
                }
            }.toMap()
        }

    /** The login was removed: forget everything saved for it. */
    suspend fun forget(profileId: Long) {
        progress.deleteProfile(profileId)
        dao.clearProfile(profileId)
        movieInfoCache.keys.removeAll { it.startsWith("$profileId:") }
        seriesInfoCache.keys.removeAll { it.startsWith("$profileId:") }
    }

    private fun yearFromName(name: String): String? =
        Regex("[(\\[]((19|20)\\d{2})[)\\]]").find(name)?.groupValues?.get(1)

    /** Movies or shows whose name has every typed word, best matches first. */
    suspend fun search(profileId: Long, section: Section, query: String, limit: Int = SEARCH_LIMIT): List<MediaItemEntity> {
        val word = SearchText.lookupWord(query) ?: return emptyList()
        val candidates = dao.search(profileId, section.key, SearchText.likePattern(word), SEARCH_CANDIDATES)
        return SearchText.filter(candidates, query, limit) { it.name }
    }

    companion object {
        const val RECENT_LIMIT = 300
        const val SEARCH_LIMIT = 60
        const val SEARCH_CANDIDATES = 2000
        const val CONTINUE_LIMIT = 20
        /** Less than this into something doesn't count as started. */
        const val MIN_RESUME_MS = 30_000L
        /** Movies are refreshed when the list is older than this. Series always refresh on open. */
        const val MOVIES_MAX_AGE_MS = 60 * 60_000L
    }
}
