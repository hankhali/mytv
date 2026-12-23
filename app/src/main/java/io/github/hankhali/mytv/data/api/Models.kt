package io.github.hankhali.mytv.data.api

/** Login details for one provider. toString never prints them, so they can't leak into logs. */
class Credentials(val server: String, val username: String, val password: String) {
    override fun toString() = "Credentials(<hidden>)"
}

data class AccountInfo(
    val status: String,
    /** Epoch millis, or null when the account never expires. */
    val expiresAt: Long?,
    val maxConnections: Int?,
    val activeConnections: Int?,
    val isTrial: Boolean,
    val allowedFormats: List<String>,
)

data class LiveCategory(val id: String, val name: String)

data class LiveStream(
    val streamId: Long,
    val num: Int,
    val name: String,
    val icon: String?,
    val categoryId: String?,
    val epgChannelId: String?,
    val added: Long?,
    val tvArchive: Boolean,
)

data class EpgEntry(
    val title: String,
    val description: String,
    /** Epoch millis. */
    val start: Long,
    val end: Long,
)
