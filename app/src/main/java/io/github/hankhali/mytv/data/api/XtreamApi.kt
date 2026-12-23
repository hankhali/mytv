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
        val text = service.get("${c.server}/player_api.php", params).use { it.string() }
        parseLenient(text)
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
            if (start < 0 || end <= start) throw e
            json.parseToJsonElement(trimmed.substring(start, end + 1))
        }
    }

    private fun parseEpgDate(value: String?): Long? = value?.let {
        runCatching { SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).parse(it)?.time }.getOrNull()
    }
}
