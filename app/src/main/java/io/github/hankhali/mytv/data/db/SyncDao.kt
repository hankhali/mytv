package io.github.hankhali.mytv.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface SyncDao {
    @Query("SELECT lastSyncAt FROM sync_state WHERE profileId = :profileId AND section = :section")
    fun observe(profileId: Long, section: String): Flow<Long?>

    @Query("SELECT lastSyncAt FROM sync_state WHERE profileId = :profileId AND section = :section")
    suspend fun get(profileId: Long, section: String): Long?

    @Upsert
    suspend fun set(state: SyncStateEntity)

    @Query("DELETE FROM sync_state WHERE profileId = :profileId")
    suspend fun clear(profileId: Long)
}
