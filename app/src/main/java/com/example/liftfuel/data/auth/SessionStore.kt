package com.example.liftfuel.data.auth

import android.content.Context

/** Remembers who is logged in between app launches. */
interface SessionStore {
    fun loadUserId(): Long?
    fun saveUserId(userId: Long?)
}

/** Keeps only the user id in private SharedPreferences (never the password). */
class SharedPreferencesSessionStore(context: Context) : SessionStore {

    private val prefs = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    override fun loadUserId(): Long? =
        prefs.getLong(KEY_USER_ID, NO_USER).takeIf { it != NO_USER }

    override fun saveUserId(userId: Long?) {
        prefs.edit().putLong(KEY_USER_ID, userId ?: NO_USER).apply()
    }

    private companion object {
        const val FILE = "session"
        const val KEY_USER_ID = "user_id"
        const val NO_USER = -1L
    }
}
