package io.github.hankhali.mytv.data.db

import androidx.room.ColumnInfo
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
    /** [KIND_XTREAM] for a provider login; [KIND_PLAYLIST] for a free channel list (then [server] is the list's link). */
    @ColumnInfo(defaultValue = KIND_XTREAM) val kind: String = KIND_XTREAM,
) {
    val isPlaylist: Boolean get() = kind == KIND_PLAYLIST

    companion object {
        const val KIND_XTREAM = "xtream"
        const val KIND_PLAYLIST = "playlist"
    }
}

/**
 * Something the user saved to Favourites. [kind] is [KIND_LIVE] for now (movies and series later);
 * [itemId] is the provider's stream id, which stays the same when the lists are refreshed.
 */
@Entity(tableName = "favourites", primaryKeys = ["profileId", "kind", "itemId"])
data class FavouriteEntity(
    val profileId: Long,
    val kind: String,
    val itemId: Long,
    val addedAt: Long,
) {
    companion object {
        const val KIND_LIVE = "live"
    }
}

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
    /** The stream's own link, for channels from a free list. Null for provider channels. */
    val url: String? = null,
)

/** Free-list channels that failed to play. They are hidden from the lists for a few days. */
@Entity(tableName = "broken_streams", primaryKeys = ["profileId", "streamId"])
data class BrokenStreamEntity(
    val profileId: Long,
    val streamId: Long,
    val failedAt: Long,
)

/** When each section was last refreshed from the server, per profile. Drives the "Updated hh:mm" label. */
@Entity(tableName = "sync_state", primaryKeys = ["profileId", "section"])
data class SyncStateEntity(
    val profileId: Long,
    val section: String,
    val lastSyncAt: Long,
)

data class SyncCounts(val added: Int, val removed: Int, val total: Int)
