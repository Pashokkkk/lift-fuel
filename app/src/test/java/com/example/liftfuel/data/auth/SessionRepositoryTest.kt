package com.example.liftfuel.data.auth

import com.example.liftfuel.data.local.dao.ReminderDao
import com.example.liftfuel.data.local.dao.UserDao
import com.example.liftfuel.data.local.entity.Reminder
import com.example.liftfuel.data.local.entity.User
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class SessionRepositoryTest {

    private val hasher = PasswordHasher(iterations = 1_000)

    @Test
    fun hasherAcceptsOnlyTheRightPassword() {
        val hashed = hasher.hash("secret123")
        assertTrue(hasher.verify("secret123", hashed.hash, hashed.salt))
        assertFalse(hasher.verify("secret124", hashed.hash, hashed.salt))
        assertFalse(hasher.verify("", hashed.hash, hashed.salt))
    }

    @Test
    fun samePasswordGetsDifferentSaltAndHash() {
        val first = hasher.hash("secret123")
        val second = hasher.hash("secret123")
        assertNotEquals(first.salt, second.salt)
        assertNotEquals(first.hash, second.hash)
    }

    @Test
    fun registerStoresHashLogsInAndCreatesReminders() = runBlocking<Unit> {
        val env = Env()
        val result = env.session.register("  Alex ", "Alex", "secret123")

        val userId = (result as AuthResult.Success).userId
        val user = env.users.rows.single()
        assertEquals("alex", user.login)
        assertFalse(user.passwordHash.contains("secret123"))
        assertEquals(userId, env.session.currentUserId.value)
        assertEquals(userId, env.store.saved)
        assertEquals(3, env.reminders.rows.size)
        assertTrue(env.reminders.rows.all { it.userId == userId })
    }

    @Test
    fun loginIsCaseInsensitiveAndChecksPassword() = runBlocking<Unit> {
        val env = Env()
        env.session.register("alex", "Alex", "secret123")
        env.session.logout()
        assertNull(env.session.currentUserId.value)

        assertEquals(AuthResult.Failure(AuthError.WRONG_CREDENTIALS), env.session.login("alex", "wrong-pass"))
        assertEquals(AuthResult.Failure(AuthError.WRONG_CREDENTIALS), env.session.login("bob", "secret123"))
        assertNull(env.session.currentUserId.value)

        val ok = env.session.login("ALEX ", "secret123")
        assertTrue(ok is AuthResult.Success)
        assertEquals(env.users.rows.single().id, env.session.currentUserId.value)
    }

    @Test
    fun registrationIsValidatedAndLoginsAreUnique() = runBlocking<Unit> {
        val env = Env()
        assertEquals(AuthResult.Failure(AuthError.LOGIN_TOO_SHORT), env.session.register("al", "Al", "secret123"))
        assertEquals(AuthResult.Failure(AuthError.NAME_EMPTY), env.session.register("alex", "  ", "secret123"))
        assertEquals(AuthResult.Failure(AuthError.PASSWORD_TOO_SHORT), env.session.register("alex", "Alex", "12345"))
        env.session.register("alex", "Alex", "secret123")
        assertEquals(AuthResult.Failure(AuthError.LOGIN_TAKEN), env.session.register("Alex", "Other", "secret456"))
        assertEquals(1, env.users.rows.size)
    }

    @Test
    fun sessionSurvivesRestartAndIsDroppedForDeletedUser() = runBlocking<Unit> {
        val env = Env()
        env.session.register("alex", "Alex", "secret123")

        // "Restart": a new repository reads the saved id.
        val restarted = SessionRepository(env.users, env.reminders, env.store, hasher, env.clock)
        assertEquals(env.users.rows.single().id, restarted.currentUserId.value)

        env.users.rows.clear()
        restarted.dropSessionIfUserMissing()
        assertNull(restarted.currentUserId.value)
        assertNull(env.store.saved)
    }

    @Test
    fun forCurrentUserFollowsLoginAndLogout() = runBlocking<Unit> {
        val env = Env()
        val flow = env.session.forCurrentUser(whenLoggedOut = "nobody") { id -> MutableStateFlow("user $id") }
        assertEquals("nobody", flow.first())
        val id = (env.session.register("alex", "Alex", "secret123") as AuthResult.Success).userId
        assertEquals("user $id", flow.first())
        env.session.deleteCurrentAccount()
        assertEquals("nobody", flow.first())
        assertTrue(env.users.rows.isEmpty())
    }

    private inner class Env {
        val users = FakeUserDao()
        val reminders = FakeReminderDao()
        val store = FakeStore()
        val clock: Clock = Clock.fixed(Instant.parse("2026-12-01T10:00:00Z"), ZoneOffset.UTC)
        val session = SessionRepository(users, reminders, store, hasher, clock)
    }

    private class FakeStore : SessionStore {
        var saved: Long? = null
        override fun loadUserId(): Long? = saved
        override fun saveUserId(userId: Long?) {
            saved = userId
        }
    }

    private class FakeUserDao : UserDao {
        val rows = mutableListOf<User>()
        private val changes = MutableStateFlow(0)

        override fun observe(id: Long): Flow<User?> = changes.map { rows.firstOrNull { it.id == id } }
        override suspend fun getById(id: Long): User? = rows.firstOrNull { it.id == id }
        override suspend fun findByLogin(login: String): User? = rows.firstOrNull { it.login == login }
        override suspend fun insert(user: User): Long {
            val id = (rows.maxOfOrNull { it.id } ?: 0) + 1
            rows += user.copy(id = id)
            changes.value++
            return id
        }
        override suspend fun setLastLogin(id: Long, at: Instant) {
            rows.replaceAll { if (it.id == id) it.copy(lastLoginAt = at) else it }
        }
        override suspend fun delete(id: Long) {
            rows.removeAll { it.id == id }
            changes.value++
        }
    }

    private class FakeReminderDao : ReminderDao {
        val rows = mutableListOf<Reminder>()
        override fun observeAll(userId: Long): Flow<List<Reminder>> = MutableStateFlow(rows.filter { it.userId == userId })
        override suspend fun get(id: Long): Reminder? = rows.firstOrNull { it.id == id }
        override suspend fun getEnabled(): List<Reminder> = rows.filter { it.enabled }
        override suspend fun insertAll(reminders: List<Reminder>): List<Long> {
            rows += reminders
            return reminders.indices.map { it.toLong() + 1 }
        }
        override suspend fun update(reminder: Reminder) = Unit
        override suspend fun setEnabled(userId: Long, id: Long, enabled: Boolean) = Unit
        override suspend fun setAllEnabled(userId: Long, enabled: Boolean) = Unit
    }
}
