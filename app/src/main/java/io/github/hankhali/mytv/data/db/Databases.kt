package io.github.hankhali.mytv.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * What the user created (accounts; later favourites and watch progress).
 * Schema changes here always get a proper migration so nothing is lost on update.
 */
@Database(
    entities = [ProfileEntity::class, FavouriteEntity::class, WatchProgressEntity::class],
    version = 4,
    exportSchema = true,
)
abstract class UserDatabase : RoomDatabase() {
    abstract fun profileDao(): ProfileDao
    abstract fun favouriteDao(): FavouriteDao
    abstract fun progressDao(): ProgressDao

    companion object {
        fun build(context: Context): UserDatabase =
            Room.databaseBuilder(context, UserDatabase::class.java, "mytv-user.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                .build()

        /** 0.3.0: logins can be a free channel list instead of a provider. */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE profiles ADD COLUMN kind TEXT NOT NULL DEFAULT 'xtream'")
            }
        }

        /** 0.5.0: Favourites. */
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `favourites` (`profileId` INTEGER NOT NULL, `kind` TEXT NOT NULL, " +
                        "`itemId` INTEGER NOT NULL, `addedAt` INTEGER NOT NULL, PRIMARY KEY(`profileId`, `kind`, `itemId`))",
                )
            }
        }

        /** 0.6.0: Movies and Series remember how far you got. */
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `watch_progress` (`profileId` INTEGER NOT NULL, `kind` TEXT NOT NULL, " +
                        "`itemId` INTEGER NOT NULL, `seriesId` INTEGER, `season` INTEGER, `episode` INTEGER, " +
                        "`title` TEXT NOT NULL, `poster` TEXT, `extension` TEXT, `positionMs` INTEGER NOT NULL, " +
                        "`durationMs` INTEGER NOT NULL, `finished` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`profileId`, `kind`, `itemId`))",
                )
            }
        }
    }
}

/**
 * Copies of provider data, only there so screens open instantly.
 * It is always refreshed from the server, so it can simply be rebuilt when its schema changes.
 */
@Database(
    entities = [
        LiveCategoryEntity::class, LiveStreamEntity::class, SyncStateEntity::class, BrokenStreamEntity::class,
        MediaCategoryEntity::class, MediaItemEntity::class,
    ],
    version = 3,
    exportSchema = true,
)
abstract class CacheDatabase : RoomDatabase() {
    abstract fun liveDao(): LiveDao
    abstract fun syncDao(): SyncDao
    abstract fun mediaDao(): MediaDao

    companion object {
        fun build(context: Context): CacheDatabase =
            Room.databaseBuilder(context, CacheDatabase::class.java, "mytv-cache.db")
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
    }
}
