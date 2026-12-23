package io.github.hankhali.mytv.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface FavouriteDao {
    /** Oldest first, so the list keeps the order things were added in. */
    @Query("SELECT itemId FROM favourites WHERE profileId = :profileId AND kind = :kind ORDER BY addedAt")
    fun observeIds(profileId: Long, kind: String): Flow<List<Long>>

    @Query("SELECT itemId FROM favourites WHERE profileId = :profileId AND kind = :kind ORDER BY addedAt")
    suspend fun ids(profileId: Long, kind: String): List<Long>

    @Query("SELECT COUNT(*) FROM favourites WHERE profileId = :profileId AND kind = :kind AND itemId = :itemId")
    suspend fun count(profileId: Long, kind: String, itemId: Long): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(favourite: FavouriteEntity)

    @Query("DELETE FROM favourites WHERE profileId = :profileId AND kind = :kind AND itemId = :itemId")
    suspend fun delete(profileId: Long, kind: String, itemId: Long)

    @Query("DELETE FROM favourites WHERE profileId = :profileId")
    suspend fun deleteProfile(profileId: Long)
}
