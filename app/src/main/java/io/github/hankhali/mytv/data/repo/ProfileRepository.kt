package io.github.hankhali.mytv.data.repo

import io.github.hankhali.mytv.data.AppError
import io.github.hankhali.mytv.data.api.AccountInfo
import io.github.hankhali.mytv.data.api.Credentials
import io.github.hankhali.mytv.data.api.ServerInput
import io.github.hankhali.mytv.data.api.ServerUrl
import io.github.hankhali.mytv.data.api.XtreamApi
import io.github.hankhali.mytv.data.db.ProfileDao
import io.github.hankhali.mytv.data.db.ProfileEntity
import io.github.hankhali.mytv.data.playlist.FreeSources
import io.github.hankhali.mytv.data.playlist.PlaylistApi
import io.github.hankhali.mytv.data.prefs.SettingsStore
import io.github.hankhali.mytv.data.security.CryptoManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import javax.net.ssl.SSLException
import kotlin.coroutines.cancellation.CancellationException

/** The selected account with its decrypted login. */
data class ActiveProfile(val profile: ProfileEntity, val credentials: Credentials) {
    val id: Long get() = profile.id
}

data class SignInResult(val profileId: Long, val account: AccountInfo)

class ProfileRepository(
    private val dao: ProfileDao,
    private val crypto: CryptoManager,
    private val settings: SettingsStore,
    private val api: XtreamApi,
    private val playlists: PlaylistApi,
    private val live: LiveRepository,
    private val vod: VodRepository,
) {
    val profiles: Flow<List<ProfileEntity>> = dao.observeAll()
    val activeId: Flow<Long?> = settings.activeProfileId

    @OptIn(ExperimentalCoroutinesApi::class)
    val active: Flow<ActiveProfile?> = settings.activeProfileId.flatMapLatest { id ->
        if (id == null) flowOf(null) else dao.observe(id).map { p -> p?.let { toActive(it) } }
    }.flowOn(Dispatchers.Default)

    suspend fun current(): ActiveProfile? = active.first()

    suspend fun get(id: Long): ProfileEntity? = dao.get(id)

    /** Null when the saved login can't be decrypted; the user then signs in again. */
    fun credentialsOf(profile: ProfileEntity): Credentials? {
        val user = crypto.decrypt(profile.usernameEnc) ?: return null
        val pass = crypto.decrypt(profile.passwordEnc) ?: return null
        return Credentials(profile.server, user, pass)
    }

    private fun toActive(profile: ProfileEntity): ActiveProfile? =
        credentialsOf(profile)?.let { ActiveProfile(profile, it) }

    /**
     * Checks the login with the server, then saves it (encrypted) and makes it the active account.
     * Signing in again to the same server and username updates that account instead of adding a copy.
     */
    suspend fun signIn(
        name: String,
        serverInput: String,
        username: String,
        password: String,
        editId: Long?,
    ): SignInResult = withContext(Dispatchers.IO) {
        val input = ServerUrl.parse(serverInput) ?: throw AppError.InvalidServer()
        val (server, info) = findWorkingServer(input, username.trim(), password.trim())
        val credentials = Credentials(server, username.trim(), password.trim())
        val now = System.currentTimeMillis()

        val existing = editId?.let { dao.get(it) }
            ?: dao.getAll().firstOrNull { it.server == server && crypto.decrypt(it.usernameEnc) == credentials.username }
        if (existing != null && existing.server != server) live.clearProfile(existing.id)

        val entity = ProfileEntity(
            id = existing?.id ?: 0L,
            name = name.trim().ifEmpty {
                existing?.name ?: "${credentials.username} @ ${ServerUrl.displayHost(server)}"
            },
            server = server,
            usernameEnc = crypto.encrypt(credentials.username),
            passwordEnc = crypto.encrypt(credentials.password),
            status = info.status,
            expiresAt = info.expiresAt,
            maxConnections = info.maxConnections,
            allowedFormats = info.allowedFormats.joinToString(","),
            createdAt = existing?.createdAt ?: now,
            lastUsedAt = now,
        )
        val id = if (existing != null) {
            dao.update(entity)
            existing.id
        } else {
            dao.insert(entity)
        }
        settings.setActiveProfileId(id)
        SignInResult(id, info)
    }

    /**
     * Tries the address as typed. When that can't connect and no port was typed, tries the ports
     * providers usually use; when https fails, tries plain http. A wrong password, expired account
     * or unknown host stops the search at once (another port wouldn't help).
     */
    private suspend fun findWorkingServer(input: ServerInput, username: String, password: String): Pair<String, AccountInfo> {
        val candidates = buildList {
            add(input.server)
            if (input.server.startsWith("https://")) add(ServerUrl.asHttp(input.server))
            if (!input.hasPort) {
                ServerUrl.COMMON_PORTS.forEach { add(ServerUrl.withPort(ServerUrl.asHttp(input.server), it)) }
            }
        }.distinct()

        var firstError: Throwable? = null
        for (server in candidates) {
            try {
                return server to api.authenticate(Credentials(server, username, password))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (firstError == null) firstError = e
                val worthAnotherTry = e is ConnectException || e is SocketTimeoutException ||
                    e is SSLException || e is AppError.NotXtreamServer || e is NoRouteToHostException
                if (!worthAnotherTry) throw e
            }
        }
        throw firstError ?: AppError.ServerUnreachable()
    }

    /**
     * Makes the built-in free channels the active "login", adding it if needed. Instant: the
     * channels download in the background when Home or Live TV opens.
     */
    suspend fun addFreeChannels(): Long = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val existing = dao.getAll().firstOrNull { it.isPlaylist && it.server == FreeSources.ALL }
        val id = if (existing != null) {
            dao.touch(existing.id, now)
            existing.id
        } else {
            val placeholder = crypto.encrypt("-") // no login; kept so the row reads like any other
            dao.insert(
                ProfileEntity(
                    name = FreeSources.NAME,
                    server = FreeSources.ALL,
                    usernameEnc = placeholder,
                    passwordEnc = placeholder,
                    status = null,
                    expiresAt = null,
                    maxConnections = null,
                    allowedFormats = "",
                    createdAt = now,
                    lastUsedAt = now,
                    kind = ProfileEntity.KIND_PLAYLIST,
                ),
            )
        }
        settings.setActiveProfileId(id)
        id
    }

    /** 0.3.0 had separate free channel packs; they become the one "Free channels" entry. */
    suspend fun foldOldFreePacks() = withContext(Dispatchers.IO) {
        val old = dao.getAll().filter { it.isPlaylist && it.server in FreeSources.OLD_PACKS }
        if (old.isEmpty()) return@withContext
        val activeWasOld = settings.activeProfileId.first() in old.map { it.id }
        old.forEach { delete(it.id) }
        if (activeWasOld || dao.getAll().isEmpty()) addFreeChannels()
    }

    suspend fun switchTo(id: Long) {
        dao.touch(id, System.currentTimeMillis())
        settings.setActiveProfileId(id)
    }

    suspend fun delete(id: Long) {
        dao.delete(id)
        live.clearProfile(id)
        live.forgetFavourites(id)
        vod.forget(id)
        settings.clearProfile(id)
        if (settings.activeProfileId.first() == id) {
            settings.setActiveProfileId(dao.getAll().firstOrNull()?.id)
        }
    }

    /** Re-reads expiry date and limits from the server. Throws when the account is no longer usable. */
    suspend fun refreshAccount(active: ActiveProfile): AccountInfo? {
        if (active.profile.isPlaylist) return null
        val info = try {
            api.authenticate(active.credentials)
        } catch (e: AppError.AccountExpired) {
            dao.update(active.profile.copy(status = "Expired", expiresAt = e.expiredAt ?: active.profile.expiresAt))
            throw e
        }
        dao.update(
            active.profile.copy(
                status = info.status,
                expiresAt = info.expiresAt,
                maxConnections = info.maxConnections,
                allowedFormats = info.allowedFormats.joinToString(","),
            ),
        )
        return info
    }
}
