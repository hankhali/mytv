package io.github.hankhali.mytv.data.api

import io.github.hankhali.mytv.data.AppError
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import retrofit2.HttpException
import java.text.SimpleDateFormat
import java.util.Locale

/** Talks to an Xtream Codes server. Every call goes to the network; caching is the repositories' job. */
class XtreamApi(private val service: XtreamService, private val json: Json) {

    /** Checks the login. Throws an [AppError] with a plain-words reason when it isn't usable. */
    suspend fun authenticate(c: Credentials): AccountInfo {
        val root = try {
            call(c, action = null)
        } catch (e: SerializationException) {
            throw AppError.NotXtreamServer()
        } catch (e: HttpException) {
            throw when (e.code()) {
                401, 403 -> AppError.WrongLogin()
                404 -> AppError.NotXtreamServer()
                else -> AppError.ServerError(e.code())
            }
        }
        if (root is JsonArray) throw AppError.WrongLogin()
        val user = (root as? JsonObject)?.obj("user_info") ?: throw AppError.WrongLogin()
        if (user.int("auth") == 0) throw AppError.WrongLogin()

        val status = user.string("status") ?: "Active"
        val expiresAt = user.long("exp_date")?.takeIf { it > 0 }?.times(1000)
        when {
            status.equals("Expired", ignoreCase = true) -> throw AppError.AccountExpired(expiresAt)
            !status.equals("Active", ignoreCase = true) ->
                throw AppError.AccountDisabled(status.lowercase(Locale.ROOT))
            expiresAt != null && expiresAt < System.currentTimeMillis() -> throw AppError.AccountExpired(expiresAt)
        }
        return AccountInfo(
            status = status,
            expiresAt = expiresAt,
            maxConnections = user.int("max_connections"),
            activeConnections = user.int("active_cons"),
            isTrial = user.flag("is_trial"),
            allowedFormats = user.array("allowed_output_formats")?.strings()?.map { it.lowercase(Locale.ROOT) }
                ?: emptyList(),
        )
    }

    suspend fun liveCategories(c: Credentials): List<LiveCategory> =
        call(c, "get_live_categories").objectList().mapNotNull { o ->
            val id = o.string("category_id") ?: return@mapNotNull null
            LiveCategory(id = id, name = o.string("category_name") ?: "Unnamed")
        }

    suspend fun liveStreams(c: Credentials): List<LiveStream> =
        call(c, "get_live_streams").objectList().mapNotNull { o ->
            val id = o.long("stream_id") ?: return@mapNotNull null
            LiveStream(
                streamId = id,
                num = o.int("num") ?: 0,
                name = o.string("name") ?: "Channel $id",
                icon = o.string("stream_icon"),
                categoryId = o.string("category_id") ?: o.array("category_ids")?.strings()?.firstOrNull(),
                epgChannelId = o.string("epg_channel_id"),
                added = o.long("added"),
                tvArchive = o.flag("tv_archive"),
            )
        }

    /** Now/next listings for one channel. */
    suspend fun shortEpg(c: Credentials, streamId: Long, limit: Int = 4): List<EpgEntry> {
        val root = call(c, "get_short_epg", mapOf("stream_id" to streamId.toString(), "limit" to limit.toString()))
        val listings = (root as? JsonObject)?.get("epg_listings")?.objectList() ?: emptyList()
        return listings.mapNotNull { o ->
            val start = o.long("start_timestamp")?.times(1000) ?: parseEpgDate(o.string("start"))
                ?: return@mapNotNull null
            val end = o.long("stop_timestamp")?.times(1000) ?: parseEpgDate(o.string("end") ?: o.string("stop"))
                ?: return@mapNotNull null
            EpgEntry(
                title = decodeMaybeBase64(o.string("title")).ifEmpty { "No title" },
                description = decodeMaybeBase64(o.string("description")),
                start = start,
                end = end,
            )
        }.sortedBy { it.start }
    }

    suspend fun vodCategories(c: Credentials): List<LiveCategory> = categories(c, "get_vod_categories")

    suspend fun seriesCategories(c: Credentials): List<LiveCategory> = categories(c, "get_series_categories")

    private suspend fun categories(c: Credentials, action: String): List<LiveCategory> =
        call(c, action).objectList().mapNotNull { o ->
            val id = o.string("category_id") ?: return@mapNotNull null
            LiveCategory(id = id, name = o.string("category_name") ?: "Unnamed")
        }

    suspend fun vodStreams(c: Credentials): List<VodStream> =
        call(c, "get_vod_streams").objectList().mapNotNull { o ->
            val id = o.long("stream_id") ?: return@mapNotNull null
            VodStream(
                streamId = id,
                name = o.string("name") ?: "Movie $id",
                poster = o.string("stream_icon") ?: o.string("cover"),
                categoryId = o.string("category_id") ?: o.array("category_ids")?.strings()?.firstOrNull(),
                rating = o.double("rating")?.takeIf { it > 0 },
                added = o.long("added")?.takeIf { it > 0 }?.times(1000),
                extension = o.string("container_extension"),
            )
        }

    suspend fun series(c: Credentials): List<SeriesItem> =
        call(c, "get_series").objectList().mapNotNull { o ->
            val id = o.long("series_id") ?: return@mapNotNull null
            SeriesItem(
                seriesId = id,
                name = o.string("name") ?: "Show $id",
                cover = o.string("cover") ?: o.string("stream_icon"),
                plot = o.string("plot"),
                genre = o.string("genre"),
                year = year(o),
                rating = o.double("rating")?.takeIf { it > 0 },
                lastModified = o.long("last_modified")?.takeIf { it > 0 }?.times(1000),
                categoryId = o.string("category_id") ?: o.array("category_ids")?.strings()?.firstOrNull(),
            )
        }

    suspend fun movieInfo(c: Credentials, streamId: Long): MovieInfo {
        val root = call(c, "get_vod_info", mapOf("vod_id" to streamId.toString())) as? JsonObject
            ?: throw AppError.NotFound()
        val info = root.obj("info") ?: JsonObject(emptyMap())
        val data = root.obj("movie_data")
        return MovieInfo(
            plot = info.string("plot") ?: info.string("description"),
            genre = info.string("genre"),
            cast = info.string("cast") ?: info.string("actors"),
            director = info.string("director"),
            year = year(info),
            rating = info.double("rating")?.takeIf { it > 0 },
            durationSecs = durationSecs(info),
            poster = info.string("movie_image") ?: info.string("cover_big"),
            backdrop = image(info, "backdrop_path"),
            extension = data?.string("container_extension"),
        )
    }

    suspend fun seriesInfo(c: Credentials, seriesId: Long): SeriesInfo {
        val root = call(c, "get_series_info", mapOf("series_id" to seriesId.toString())) as? JsonObject
            ?: throw AppError.NotFound()
        val info = root.obj("info") ?: JsonObject(emptyMap())
        // "episodes" is usually {"1": [...], "2": [...]}, but some panels send a list of lists.
        val groups: List<Pair<Int?, JsonElement>> = when (val e = root["episodes"]) {
            is JsonObject -> e.entries.map { (k, v) -> k.toIntOrNull() to v }
            is JsonArray -> e.map { null to it }
            else -> emptyList()
        }
        val episodes = groups.flatMap { (seasonKey, list) ->
            list.objectList().mapNotNull { o ->
                val id = o.long("id") ?: return@mapNotNull null
                val epInfo = o.obj("info") ?: JsonObject(emptyMap())
                val season = o.int("season") ?: seasonKey ?: 1
                val number = o.int("episode_num") ?: 0
                Episode(
                    id = id,
                    season = season,
                    number = number,
                    title = o.string("title")?.let { cleanEpisodeTitle(it) } ?: "Episode $number",
                    extension = o.string("container_extension"),
                    plot = epInfo.string("plot"),
                    durationSecs = durationSecs(epInfo),
                    image = epInfo.string("movie_image") ?: epInfo.string("cover_big"),
                )
            }
        }.distinctBy { it.id }.sortedWith(compareBy({ it.season }, { it.number }))
        return SeriesInfo(
            name = info.string("name"),
            plot = info.string("plot"),
            genre = info.string("genre"),
            cast = info.string("cast"),
            year = year(info),
            rating = info.double("rating")?.takeIf { it > 0 },
            cover = info.string("cover"),
            backdrop = image(info, "backdrop_path"),
            episodes = episodes,
        )
    }

    private fun year(o: JsonObject): String? =
        (o.string("releaseDate") ?: o.string("releasedate") ?: o.string("release_date") ?: o.string("year"))
            ?.let { Regex("(19|20)\\d{2}").find(it)?.value }

    private fun durationSecs(o: JsonObject): Long? =
        o.long("duration_secs")?.takeIf { it > 0 } ?: o.string("duration")?.let { text ->
            val parts = text.split(':').mapNotNull { it.trim().toLongOrNull() }
            when (parts.size) {
                3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
                2 -> parts[0] * 60 + parts[1]
                else -> null
            }?.takeIf { it > 0 }
        }

    /** An image field that may be a link or a list of links. */
    private fun image(o: JsonObject, key: String): String? =
        o.array(key)?.strings()?.firstOrNull() ?: o.string(key)

    /** Many panels repeat the show's name in every episode title ("Show - S01E02 - Title"). Keep only the end. */
    private fun cleanEpisodeTitle(title: String): String {
        val match = Regex("[Ss]\\d{1,2}\\s*[Ee]\\d{1,3}\\s*[-–:]?\\s*(.*)$").find(title)
        val rest = match?.groupValues?.get(1)?.trim()
        return if (match != null && !rest.isNullOrEmpty()) rest else title.trim()
    }

    private suspend fun call(
        c: Credentials,
        action: String?,
        extra: Map<String, String> = emptyMap(),
    ): JsonElement = withContext(Dispatchers.IO) {
        val params = linkedMapOf("username" to c.username, "password" to c.password)
        if (action != null) params["action"] = action
        params.putAll(extra)
        // A new value on every request, so no proxy or CDN in front of the provider can answer from its cache.
        params["_"] = System.currentTimeMillis().toString()
        val url = "${c.server}/player_api.php"
        // Some providers only answer apps they recognise. When one sends a page or a refusal instead of
        // data, try the other common player names and keep the first one that gets real data.
        var first: Exception? = null
        for (agent in UserAgents.tryOrder()) {
            try {
                val parsed = parseLenient(service.get(agent, url, params).use { it.string() })
                UserAgents.use(agent)
                return@withContext parsed
            } catch (e: SerializationException) {
                if (first == null) first = e
            } catch (e: HttpException) {
                if (e.code() !in REFUSED) throw e
                if (first == null) first = e
            }
        }
        throw first!!
    }

    /** Parses JSON, tolerating a BOM and PHP warnings printed before or after the real data. */
    private fun parseLenient(text: String): JsonElement {
        val trimmed = text.trim().removePrefix("﻿").trim()
        if (trimmed.isEmpty()) throw SerializationException("Empty response")
        return try {
            json.parseToJsonElement(trimmed)
        } catch (e: SerializationException) {
            val start = trimmed.indexOfFirst { it == '{' || it == '[' }
            val end = trimmed.indexOfLast { it == '}' || it == ']' }
            if (start < 0 || end <= start) throw NotDataException.from(trimmed)
            try {
                json.parseToJsonElement(trimmed.substring(start, end + 1))
            } catch (_: SerializationException) {
                throw NotDataException.from(trimmed)
            }
        }
    }

    private fun parseEpgDate(value: String?): Long? = value?.let {
        runCatching { SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).parse(it)?.time }.getOrNull()
    }

    private companion object {
        /** Answers a provider gives apps it doesn't accept (or that a bot filter in front of it gives). */
        val REFUSED = setOf(400, 401, 403, 405, 406, 451, 503)
    }
}
