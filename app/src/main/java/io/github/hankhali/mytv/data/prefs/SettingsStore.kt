package io.github.hankhali.mytv.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/** How much video the player keeps ready. Bigger copes better with slow connections but starts slower. */
enum class BufferSize(val label: String, val minMs: Int, val maxMs: Int, val playMs: Int, val rebufferMs: Int) {
    SMALL("Small", 10_000, 30_000, 1_500, 3_000),
    NORMAL("Normal", 20_000, 50_000, 2_500, 5_000),
    LARGE("Large", 40_000, 120_000, 4_000, 8_000),
}

data class PlayerSettings(
    val buffer: BufferSize = BufferSize.NORMAL,
    /** ISO language code such as "en" or "ar", or null for the stream's default. */
    val audioLanguage: String? = null,
    val subtitleLanguage: String? = null,
)

data class LastChannel(val streamId: Long, val categoryId: String?)

class SettingsStore(context: Context) {
    private val store = context.applicationContext.settingsDataStore

    private val data: Flow<Preferences> = store.data.catch { e ->
        if (e is IOException) emit(emptyPreferences()) else throw e
    }

    val activeProfileId: Flow<Long?> = data.map { it[KEY_ACTIVE_PROFILE] }.distinctUntilChanged()

    suspend fun setActiveProfileId(id: Long?) {
        store.edit {
            if (id == null) {
                it.remove(KEY_ACTIVE_PROFILE)
            } else {
                it[KEY_ACTIVE_PROFILE] = id
            }
        }
    }

    /** False until the welcome screen has been shown once. */
    val welcomeSeen: Flow<Boolean> = data.map { it[KEY_WELCOME_SEEN] ?: false }.distinctUntilChanged()

    suspend fun setWelcomeSeen() {
        store.edit { it[KEY_WELCOME_SEEN] = true }
    }

    val playerSettings: Flow<PlayerSettings> = data.map { p ->
        PlayerSettings(
            buffer = p[KEY_BUFFER]?.let { name -> BufferSize.entries.firstOrNull { it.name == name } }
                ?: BufferSize.NORMAL,
            audioLanguage = p[KEY_AUDIO_LANGUAGE],
            subtitleLanguage = p[KEY_SUBTITLE_LANGUAGE],
        )
    }

    suspend fun setBuffer(size: BufferSize) {
        store.edit { it[KEY_BUFFER] = size.name }
    }

    /**
     * Minutes without a button press before Live TV asks "Still watching?" and then switches to
     * the Quran channel. 0 means off.
     */
    val idleMinutes: Flow<Int> = data.map { it[KEY_IDLE_MINUTES] ?: DEFAULT_IDLE_MINUTES }.distinctUntilChanged()

    suspend fun setIdleMinutes(minutes: Int) {
        store.edit { it[KEY_IDLE_MINUTES] = minutes }
    }

    fun lastChannel(profileId: Long): Flow<LastChannel?> = data.map { p ->
        p[lastChannelKey(profileId)]?.let { LastChannel(it, p[lastCategoryKey(profileId)]) }
    }.distinctUntilChanged()

    suspend fun setLastChannel(profileId: Long, streamId: Long, categoryId: String?) {
        store.edit {
            it[lastChannelKey(profileId)] = streamId
            if (categoryId == null) {
                it.remove(lastCategoryKey(profileId))
            } else {
                it[lastCategoryKey(profileId)] = categoryId
            }
        }
    }

    suspend fun clearProfile(profileId: Long) {
        store.edit {
            it.remove(lastChannelKey(profileId))
            it.remove(lastCategoryKey(profileId))
        }
    }

    companion object {
        const val DEFAULT_IDLE_MINUTES = 120

        /** The choices in Settings, in the order OK cycles through them. 0 is off. */
        val IDLE_CHOICES = listOf(30, 60, 120, 180, 240, 0)

        private val KEY_IDLE_MINUTES = intPreferencesKey("idle_minutes")
        private val KEY_ACTIVE_PROFILE = longPreferencesKey("active_profile_id")
        private val KEY_WELCOME_SEEN = booleanPreferencesKey("welcome_seen")
        private val KEY_BUFFER = stringPreferencesKey("player_buffer")
        private val KEY_AUDIO_LANGUAGE = stringPreferencesKey("player_audio_language")
        private val KEY_SUBTITLE_LANGUAGE = stringPreferencesKey("player_subtitle_language")

        private fun lastChannelKey(profileId: Long) = longPreferencesKey("last_channel_$profileId")
        private fun lastCategoryKey(profileId: Long) = stringPreferencesKey("last_category_$profileId")
    }
}
