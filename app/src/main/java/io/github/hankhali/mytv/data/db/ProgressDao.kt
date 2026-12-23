package io.github.hankhali.mytv.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface ProgressDao {
    @Query("SELECT * FROM watch_progress WHERE profileId = :profileId AND kind = :kind AND itemId = :itemId")
    fun observe(profileId: Long, kind: String, itemId: Long): Flow<WatchProgressEntity?>

    @Query("SELECT * FROM watch_progress WHERE profileId = :profileId AND kind = :kind AND itemId = :itemId")
    suspend fun get(profileId: Long, kind: String, itemId: Long): WatchProgressEntity?

    @Query("SELECT * FROM watch_progress WHERE profileId = :profileId AND kind = 'episode' AND seriesId = :seriesId")
    fun observeSeries(profileId: Long, seriesId: Long): Flow<List<WatchProgressEntity>>

    /** Newest first. Episodes of the same show are collapsed into the latest one by the repository. */
    @Query("SELECT * FROM watch_progress WHERE profileId = :profileId ORDER BY updatedAt DESC LIMIT 200")
    fun observeRecent(profileId: Long): Flow<List<WatchProgressEntity>>

    @Upsert
    suspend fun upsert(progress: WatchProgressEntity)

    @Query("DELETE FROM watch_progress WHERE profileId = :profileId AND kind = :kind AND itemId = :itemId")
    suspend fun delete(profileId: Long, kind: String, itemId: Long)

    @Query("DELETE FROM watch_progress WHERE profileId = :profileId")
    suspend fun deleteProfile(profileId: Long)
}
