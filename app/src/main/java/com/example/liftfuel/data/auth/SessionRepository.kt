package com.example.liftfuel.data.auth

import com.example.liftfuel.data.local.dao.ReminderDao
import com.example.liftfuel.data.local.dao.UserDao
import com.example.liftfuel.data.local.entity.User
import com.example.liftfuel.data.seed.ReminderSeed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext
import java.time.Clock

enum class AuthError {
    LOGIN_TOO_SHORT,
    NAME_EMPTY,
    PASSWORD_TOO_SHORT,
    LOGIN_TAKEN,
    WRONG_CREDENTIALS,
}

sealed interface AuthResult {
    data class Success(val userId: Long) : AuthResult
    data class Failure(val error: AuthError) : AuthResult
}

/**
 * Local accounts: register, log in, log out. Every screen reads [currentUserId] to know
 * whose data to show, so switching accounts updates the whole app automatically.
 */
class SessionRepository(
    private val users: UserDao,
    private val reminders: ReminderDao,
    private val store: SessionStore,
    private val hasher: PasswordHasher,
    private val clock: Clock,
) {
    private val _currentUserId = MutableStateFlow(store.loadUserId())

    /** Null while nobody is logged in. */
    val currentUserId: StateFlow<Long?> = _currentUserId.asStateFlow()

    fun observeUser(userId: Long): Flow<User?> = users.observe(userId)

    /**
     * Data of whoever is logged in. Switches to the new user's data on login/logout,
     * and gives [whenLoggedOut] while nobody is logged in.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun <T> forCurrentUser(whenLoggedOut: T, block: (userId: Long) -> Flow<T>): Flow<T> =
        _currentUserId.flatMapLatest { id -> if (id == null) flowOf(whenLoggedOut) else block(id) }

    suspend fun register(login: String, displayName: String, password: String): AuthResult {
        val normalized = normalize(login)
        val name = displayName.trim()
        validateRegistration(normalized, name, password)?.let { return AuthResult.Failure(it) }
        if (users.findByLogin(normalized) != null) return AuthResult.Failure(AuthError.LOGIN_TAKEN)

        val hashed = withContext(Dispatchers.Default) { hasher.hash(password) }
        val now = clock.instant()
        val userId = users.insert(
            User(
                login = normalized,
                displayName = name,
                passwordHash = hashed.hash,
                passwordSalt = hashed.salt,
                createdAt = now,
                lastLoginAt = now,
            ),
        )
        reminders.insertAll(ReminderSeed.defaults(userId))
        setCurrentUser(userId)
        return AuthResult.Success(userId)
    }

    suspend fun login(login: String, password: String): AuthResult {
        val user = users.findByLogin(normalize(login))
            ?: return AuthResult.Failure(AuthError.WRONG_CREDENTIALS)
        val ok = withContext(Dispatchers.Default) { hasher.verify(password, user.passwordHash, user.passwordSalt) }
        if (!ok) return AuthResult.Failure(AuthError.WRONG_CREDENTIALS)
        users.setLastLogin(user.id, clock.instant())
        setCurrentUser(user.id)
        return AuthResult.Success(user.id)
    }

    fun logout() = setCurrentUser(null)

    /** Deletes the account and, through ON DELETE CASCADE, everything the user logged. */
    suspend fun deleteCurrentAccount() {
        val id = _currentUserId.value ?: return
        users.delete(id)
        logout()
    }

    /** Called on start: forgets a saved id whose user no longer exists (e.g. after a reset). */
    suspend fun dropSessionIfUserMissing() {
        val id = _currentUserId.value ?: return
        if (users.getById(id) == null) logout()
    }

    private fun setCurrentUser(userId: Long?) {
        store.saveUserId(userId)
        _currentUserId.value = userId
    }

    companion object {
        const val MIN_LOGIN_LENGTH = 3
        const val MIN_PASSWORD_LENGTH = 6

        fun normalize(login: String): String = login.trim().lowercase()

        /** Shared with the UI so it can show errors before submitting. */
        fun validateRegistration(login: String, displayName: String, password: String): AuthError? = when {
            normalize(login).length < MIN_LOGIN_LENGTH -> AuthError.LOGIN_TOO_SHORT
            displayName.isBlank() -> AuthError.NAME_EMPTY
            password.length < MIN_PASSWORD_LENGTH -> AuthError.PASSWORD_TOO_SHORT
            else -> null
        }
    }
}
