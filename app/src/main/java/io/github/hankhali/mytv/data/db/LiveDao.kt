package io.github.hankhali.mytv.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
abstract class LiveDao {
    @Query("SELECT * FROM live_categories WHERE profileId = :profileId ORDER BY sortOrder")
    abstract fun observeCategories(profileId: Long): Flow<List<LiveCategoryEntity>>

    @Query("SELECT * FROM live_streams WHERE profileId = :profileId AND categoryId = :categoryId AND streamId NOT IN (SELECT streamId FROM broken_streams WHERE profileId = :profileId AND failedAt > :since) ORDER BY sortOrder")
    abstract fun observeStreams(profileId: Long, categoryId: String, since: Long): Flow<List<LiveStreamEntity>>

    @Query("SELECT * FROM live_streams WHERE profileId = :profileId AND streamId NOT IN (SELECT streamId FROM broken_streams WHERE profileId = :profileId AND failedAt > :since) ORDER BY sortOrder")
    abstract fun observeAllStreams(profileId: Long, since: Long): Flow<List<LiveStreamEntity>>

    @Query("SELECT * FROM live_streams WHERE profileId = :profileId AND categoryId = :categoryId AND streamId NOT IN (SELECT streamId FROM broken_streams WHERE profileId = :profileId AND failedAt > :since) ORDER BY sortOrder")
    abstract suspend fun streams(profileId: Long, categoryId: String, since: Long): List<LiveStreamEntity>

    @Query("SELECT * FROM live_streams WHERE profileId = :profileId AND streamId NOT IN (SELECT streamId FROM broken_streams WHERE profileId = :profileId AND failedAt > :since) ORDER BY sortOrder")
    abstract suspend fun allStreams(profileId: Long, since: Long): List<LiveStreamEntity>

    /** Channel names containing [pattern] (a LIKE pattern, escaped with '\\'), leaving out ones that failed lately. */
    @Query("SELECT * FROM live_streams WHERE profileId = :profileId AND name LIKE :pattern ESCAPE '\\' AND streamId NOT IN (SELECT streamId FROM broken_streams WHERE profileId = :profileId AND failedAt > :since) ORDER BY sortOrder LIMIT :limit")
    abstract suspend fun search(profileId: Long, pattern: String, since: Long, limit: Int): List<LiveStreamEntity>

    @Query("SELECT * FROM live_streams WHERE profileId = :profileId AND streamId IN (:ids)")
    abstract fun observeStreamsByIds(profileId: Long, ids: List<Long>): Flow<List<LiveStreamEntity>>

    @Query("SELECT * FROM live_streams WHERE profileId = :profileId AND streamId IN (:ids)")
    abstract suspend fun streamsByIds(profileId: Long, ids: List<Long>): List<LiveStreamEntity>

    @Query("SELECT * FROM live_streams WHERE profileId = :profileId AND streamId = :streamId")
    abstract suspend fun stream(profileId: Long, streamId: Long): LiveStreamEntity?

    @Query("SELECT COUNT(*) FROM live_streams WHERE profileId = :profileId")
    abstract suspend fun countStreams(profileId: Long): Int

    @Query("SELECT categoryId FROM live_categories WHERE profileId = :profileId")
    abstract suspend fun categoryIds(profileId: Long): List<String>

    @Query("SELECT streamId FROM live_streams WHERE profileId = :profileId")
    abstract suspend fun streamIds(profileId: Long): List<Long>

    @Upsert
    abstract suspend fun upsertCategories(items: List<LiveCategoryEntity>)

    @Upsert
    abstract suspend fun upsertStreams(items: List<LiveStreamEntity>)

    @Query("DELETE FROM live_categories WHERE profileId = :profileId AND categoryId IN (:ids)")
    abstract suspend fun deleteCategories(profileId: Long, ids: List<String>)

    @Query("DELETE FROM live_streams WHERE profileId = :profileId AND streamId IN (:ids)")
    abstract suspend fun deleteStreams(profileId: Long, ids: List<Long>)

    @Query("DELETE FROM live_categories WHERE profileId = :profileId")
    abstract suspend fun clearCategories(profileId: Long)

    @Query("DELETE FROM live_streams WHERE profileId = :profileId")
    abstract suspend fun clearStreams(profileId: Long)

    /**
     * Makes the cache match the server in one transaction: adds new entries, updates changed ones,
     * and removes the ones the provider deleted. Screens see a single, consistent change.
     */
    @Transaction
    open suspend fun sync(
        profileId: Long,
        categories: List<LiveCategoryEntity>,
        streams: List<LiveStreamEntity>,
    ): SyncCounts {
        val newCategoryIds = categories.mapTo(HashSet()) { it.categoryId }
        val goneCategories = categoryIds(profileId).filterNot { it in newCategoryIds }
        upsertCategories(categories)
        // Chunked: old Android versions allow at most 999 values in one SQL statement.
        goneCategories.chunked(500).forEach { deleteCategories(profileId, it) }

        val oldStreamIds = streamIds(profileId).toHashSet()
        val newStreamIds = streams.mapTo(HashSet()) { it.streamId }
        val goneStreams = oldStreamIds.filterNot { it in newStreamIds }
        val added = newStreamIds.count { it !in oldStreamIds }
        upsertStreams(streams)
        goneStreams.chunked(500).forEach { deleteStreams(profileId, it) }
        return SyncCounts(added = added, removed = goneStreams.size, total = newStreamIds.size)
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun markBroken(item: BrokenStreamEntity)

    @Query("DELETE FROM broken_streams WHERE profileId = :profileId AND streamId = :streamId")
    abstract suspend fun unmarkBroken(profileId: Long, streamId: Long)

    @Query("DELETE FROM broken_streams WHERE profileId = :profileId")
    abstract suspend fun clearBroken(profileId: Long)

    @Transaction
    open suspend fun clearProfile(profileId: Long) {
        clearCategories(profileId)
        clearStreams(profileId)
        clearBroken(profileId)
    }
}
