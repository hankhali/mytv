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

/** A movie in the provider's list. */
data class VodStream(
    val streamId: Long,
    val name: String,
    val poster: String?,
    val categoryId: String?,
    val rating: Double?,
    /** Epoch millis. */
    val added: Long?,
    val extension: String?,
)

/** A show in the provider's list. [lastModified] changes whenever the provider adds an episode. */
data class SeriesItem(
    val seriesId: Long,
    val name: String,
    val cover: String?,
    val plot: String?,
    val genre: String?,
    val year: String?,
    val rating: Double?,
    /** Epoch millis. */
    val lastModified: Long?,
    val categoryId: String?,
)

data class MovieInfo(
    val plot: String?,
    val genre: String?,
    val cast: String?,
    val director: String?,
    val year: String?,
    val rating: Double?,
    val durationSecs: Long?,
    val poster: String?,
    val backdrop: String?,
    val extension: String?,
)

data class Episode(
    val id: Long,
    val season: Int,
    val number: Int,
    val title: String,
    val extension: String?,
    val plot: String?,
    val durationSecs: Long?,
    val image: String?,
)

data class SeriesInfo(
    val name: String?,
    val plot: String?,
    val genre: String?,
    val cast: String?,
    val year: String?,
    val rating: Double?,
    val cover: String?,
    val backdrop: String?,
    /** Every episode, sorted by season then episode number. */
    val episodes: List<Episode>,
) {
    val seasons: List<Int> get() = episodes.map { it.season }.distinct().sorted()
}
