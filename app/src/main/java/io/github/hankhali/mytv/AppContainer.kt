package io.github.hankhali.mytv

import android.content.Context
import android.os.Build
import io.github.hankhali.mytv.data.api.NoCacheInterceptor
import io.github.hankhali.mytv.data.api.UserAgents
import io.github.hankhali.mytv.data.api.XtreamApi
import io.github.hankhali.mytv.data.api.XtreamService
import io.github.hankhali.mytv.data.db.CacheDatabase
import io.github.hankhali.mytv.data.db.UserDatabase
import io.github.hankhali.mytv.data.playlist.PlaylistApi
import io.github.hankhali.mytv.data.prefs.SettingsStore
import io.github.hankhali.mytv.data.repo.LiveRepository
import io.github.hankhali.mytv.data.repo.ProfileRepository
import io.github.hankhali.mytv.data.repo.VodRepository
import io.github.hankhali.mytv.data.security.CryptoManager
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import java.util.concurrent.TimeUnit

/** Creates the app's shared objects once. Screens get them through [io.github.hankhali.mytv.ui.appViewModel]. */
class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext

    init {
        UserAgents.init(appContext, "mytv/${BuildConfig.VERSION_NAME} (Linux; Android ${Build.VERSION.RELEASE})")
    }

    /** The name sent to the provider: mytv's own, or the one [UserAgents] found the provider accepts. */
    val userAgent: String get() = UserAgents.current

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    /** For player_api.php calls. No HTTP cache is configured, and every request says no-cache. */
    val apiClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .addInterceptor(NoCacheInterceptor())
        .build()

    /** For video streams. Shares the connection pool but not the API headers. */
    val streamClient: OkHttpClient = apiClient.newBuilder()
        .apply { interceptors().clear() }
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val service: XtreamService = Retrofit.Builder()
        .baseUrl("http://localhost/") // every call passes a full URL; this is only required by Retrofit
        .client(apiClient)
        .build()
        .create(XtreamService::class.java)

    val api = XtreamApi(service, json)
    val userDb = UserDatabase.build(appContext)
    val cacheDb = CacheDatabase.build(appContext)
    val settings = SettingsStore(appContext)
    val crypto = CryptoManager()
    val playlists = PlaylistApi(apiClient)
    val live = LiveRepository(api, playlists, cacheDb, userDb.favouriteDao())
    val vod = VodRepository(api, cacheDb, userDb.favouriteDao(), userDb.progressDao())
    val profiles = ProfileRepository(userDb.profileDao(), crypto, settings, api, playlists, live, vod)
}
