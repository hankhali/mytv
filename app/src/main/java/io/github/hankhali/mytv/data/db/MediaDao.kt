package io.github.hankhali.mytv.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
abstract class MediaDao {
    // Newest first everywhere: movies by when they were added, shows by when they last got an episode.
    @Query("SELECT * FROM media_categories WHERE profileId = :profileId AND section = :section ORDER BY sortOrder")
    abstract fun observeCategories(profileId: Long, section: String): Flow<List<MediaCategoryEntity>>

    @Query("SELECT * FROM media_items WHERE profileId = :profileId AND section = :section AND categoryId = :categoryId ORDER BY added IS NULL, added DESC, sortOrder")
    abstract fun observeItems(profileId: Long, section: String, categoryId: String): Flow<List<MediaItemEntity>>

    @Query("SELECT * FROM media_items WHERE profileId = :profileId AND section = :section ORDER BY added IS NULL, added DESC, sortOrder")
    abstract fun observeAll(profileId: Long, section: String): Flow<List<MediaItemEntity>>

    /** Newest first: recently added movies, or shows that recently got new episodes. */
    @Query("SELECT * FROM media_items WHERE profileId = :profileId AND section = :section AND added IS NOT NULL ORDER BY added DESC LIMIT :limit")
    abstract fun observeRecent(profileId: Long, section: String, limit: Int): Flow<List<MediaItemEntity>>

    /** Names containing [pattern] (a LIKE pattern, escaped with '\\'), newest first. */
    @Query("SELECT * FROM media_items WHERE profileId = :profileId AND section = :section AND name LIKE :pattern ESCAPE '\\' ORDER BY added IS NULL, added DESC, sortOrder LIMIT :limit")
    abstract suspend fun search(profileId: Long, section: String, pattern: String, limit: Int): List<MediaItemEntity>

    @Query("SELECT * FROM media_items WHERE profileId = :profileId AND section = :section AND itemId IN (:ids)")
    abstract fun observeByIds(profileId: Long, section: String, ids: List<Long>): Flow<List<MediaItemEntity>>

    @Query("SELECT * FROM media_items WHERE profileId = :profileId AND section = :section AND itemId = :itemId")
    abstract fun observeItem(profileId: Long, section: String, itemId: Long): Flow<MediaItemEntity?>

    @Query("SELECT * FROM media_items WHERE profileId = :profileId AND section = :section AND itemId = :itemId")
    abstract suspend fun item(profileId: Long, section: String, itemId: Long): MediaItemEntity?

    @Query("SELECT COUNT(*) FROM media_items WHERE profileId = :profileId AND section = :section")
    abstract suspend fun count(profileId: Long, section: String): Int

    @Query("SELECT categoryId FROM media_categories WHERE profileId = :profileId AND section = :section")
    abstract suspend fun categoryIds(profileId: Long, section: String): List<String>

    @Query("SELECT itemId FROM media_items WHERE profileId = :profileId AND section = :section")
    abstract suspend fun itemIds(profileId: Long, section: String): List<Long>

    @Upsert
    abstract suspend fun upsertCategories(items: List<MediaCategoryEntity>)

    @Upsert
    abstract suspend fun upsertItems(items: List<MediaItemEntity>)

    @Query("DELETE FROM media_categories WHERE profileId = :profileId AND section = :section AND categoryId IN (:ids)")
    abstract suspend fun deleteCategories(profileId: Long, section: String, ids: List<String>)

    @Query("DELETE FROM media_items WHERE profileId = :profileId AND section = :section AND itemId IN (:ids)")
    abstract suspend fun deleteItems(profileId: Long, section: String, ids: List<Long>)

    @Query("DELETE FROM media_categories WHERE profileId = :profileId")
    abstract suspend fun clearCategories(profileId: Long)

    @Query("DELETE FROM media_items WHERE profileId = :profileId")
    abstract suspend fun clearItems(profileId: Long)

    /** Makes the cache match the server in one go: new ones added, changed ones updated, removed ones deleted. */
    @Transaction
    open suspend fun sync(
        profileId: Long,
        section: String,
        categories: List<MediaCategoryEntity>,
        items: List<MediaItemEntity>,
    ): SyncCounts {
        val newCategoryIds = categories.mapTo(HashSet()) { it.categoryId }
        val goneCategories = categoryIds(profileId, section).filterNot { it in newCategoryIds }
        upsertCategories(categories)
        goneCategories.chunked(500).forEach { deleteCategories(profileId, section, it) }

        val oldIds = itemIds(profileId, section).toHashSet()
        val newIds = items.mapTo(HashSet()) { it.itemId }
        val gone = oldIds.filterNot { it in newIds }
        val added = newIds.count { it !in oldIds }
        // Chunked: big providers have tens of thousands of movies.
        items.chunked(2000).forEach { upsertItems(it) }
        gone.chunked(500).forEach { deleteItems(profileId, section, it) }
        return SyncCounts(added = added, removed = gone.size, total = newIds.size)
    }

    @Transaction
    open suspend fun clearProfile(profileId: Long) {
        clearCategories(profileId)
        clearItems(profileId)
    }
}
