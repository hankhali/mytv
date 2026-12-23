package io.github.hankhali.mytv.data.repo

import io.github.hankhali.mytv.data.AppError
import io.github.hankhali.mytv.data.api.AccountInfo
import io.github.hankhali.mytv.data.api.Credentials
import io.github.hankhali.mytv.data.api.ServerUrl
import io.github.hankhali.mytv.data.api.XtreamApi
import io.github.hankhali.mytv.data.db.ProfileDao
import io.github.hankhali.mytv.data.db.ProfileEntity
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
    private val live: LiveRepository,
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
        val server = ServerUrl.normalize(serverInput) ?: throw AppError.InvalidServer()
        val credentials = Credentials(server, username.trim(), password.trim())
        val info = api.authenticate(credentials)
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

    suspend fun switchTo(id: Long) {
        dao.touch(id, System.currentTimeMillis())
        settings.setActiveProfileId(id)
    }

    suspend fun delete(id: Long) {
        dao.delete(id)
        live.clearProfile(id)
        settings.clearProfile(id)
        if (settings.activeProfileId.first() == id) {
            settings.setActiveProfileId(dao.getAll().firstOrNull()?.id)
        }
    }

    /** Re-reads expiry date and limits from the server. Throws when the account is no longer usable. */
    suspend fun refreshAccount(active: ActiveProfile): AccountInfo {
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
