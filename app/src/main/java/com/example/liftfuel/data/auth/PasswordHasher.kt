package com.example.liftfuel.data.auth

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Salted PBKDF2-HMAC-SHA256 password hashing (built into Android 8.0+, no library needed).
 * Only the hash and the salt are stored; the password itself never touches the database.
 */
class PasswordHasher(
    private val iterations: Int = DEFAULT_ITERATIONS,
    private val random: SecureRandom = SecureRandom(),
) {
    data class Hashed(val hash: String, val salt: String)

    fun hash(password: String): Hashed {
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        return Hashed(hash = encode(derive(password, salt)), salt = encode(salt))
    }

    /** Constant-time comparison, so timing doesn't reveal how much of the hash matched. */
    fun verify(password: String, hash: String, salt: String): Boolean {
        val expected = Base64.getDecoder().decode(hash)
        val actual = derive(password, Base64.getDecoder().decode(salt))
        return MessageDigest.isEqual(expected, actual)
    }

    private fun derive(password: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, iterations, KEY_BITS)
        try {
            return SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun encode(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)

    companion object {
        private const val ALGORITHM = "PBKDF2WithHmacSHA256"
        private const val DEFAULT_ITERATIONS = 60_000
        private const val SALT_BYTES = 16
        private const val KEY_BITS = 256
    }
}
