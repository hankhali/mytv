package io.github.hankhali.mytv.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * What the user created (accounts; later favourites and watch progress).
 * Schema changes here always get a proper migration so nothing is lost on update.
 */
@Database(entities = [ProfileEntity::class], version = 1, exportSchema = true)
abstract class UserDatabase : RoomDatabase() {
    abstract fun profileDao(): ProfileDao

    companion object {
        fun build(context: Context): UserDatabase =
            Room.databaseBuilder(context, UserDatabase::class.java, "mytv-user.db").build()
    }
}

/**
 * Copies of provider data, only there so screens open instantly.
 * It is always refreshed from the server, so it can simply be rebuilt when its schema changes.
 */
@Database(
    entities = [LiveCategoryEntity::class, LiveStreamEntity::class, SyncStateEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class CacheDatabase : RoomDatabase() {
    abstract fun liveDao(): LiveDao
    abstract fun syncDao(): SyncDao

    companion object {
        fun build(context: Context): CacheDatabase =
            Room.databaseBuilder(context, CacheDatabase::class.java, "mytv-cache.db")
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
    }
}
