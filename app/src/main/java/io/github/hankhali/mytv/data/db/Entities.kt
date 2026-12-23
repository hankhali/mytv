package io.github.hankhali.mytv.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

// ---- User database: things the user created. Kept across updates with real migrations. ----

@Entity(tableName = "profiles")
data class ProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val server: String,
    /** Encrypted with the Android Keystore key (see CryptoManager). */
    val usernameEnc: String,
    val passwordEnc: String,
    val status: String?,
    val expiresAt: Long?,
    val maxConnections: Int?,
    /** Comma separated, e.g. "m3u8,ts". */
    val allowedFormats: String,
    val createdAt: Long,
    val lastUsedAt: Long,
)

// ---- Cache database: copies of provider data. Only there so screens open fast. ----

@Entity(tableName = "live_categories", primaryKeys = ["profileId", "categoryId"])
data class LiveCategoryEntity(
    val profileId: Long,
    val categoryId: String,
    val name: String,
    val sortOrder: Int,
)

@Entity(
    tableName = "live_streams",
    primaryKeys = ["profileId", "streamId"],
    indices = [Index(value = ["profileId", "categoryId"])],
)
data class LiveStreamEntity(
    val profileId: Long,
    val streamId: Long,
    val num: Int,
    val name: String,
    val icon: String?,
    val categoryId: String?,
    val epgChannelId: String?,
    val added: Long?,
    val tvArchive: Boolean,
    val sortOrder: Int,
)

/** When each section was last refreshed from the server, per profile. Drives the "Updated hh:mm" label. */
@Entity(tableName = "sync_state", primaryKeys = ["profileId", "section"])
data class SyncStateEntity(
    val profileId: Long,
    val section: String,
    val lastSyncAt: Long,
)

data class SyncCounts(val added: Int, val removed: Int, val total: Int)
