package com.example.add1.server

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

private val random = SecureRandom()

/** No 0/O or 1/I/L, because people read these out and type them at the kiosk. */
private const val CODE_ALPHABET = "23456789ABCDEFGHJKMNPQRSTUVWXYZ"

fun randomCode(length: Int): String =
    (1..length).map { CODE_ALPHABET[random.nextInt(CODE_ALPHABET.length)] }.joinToString("")

fun randomPatientCode(): String = (100_000 + random.nextInt(900_000)).toString()

fun randomToken(): String =
    Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32).also(random::nextBytes))

/** Session tokens are stored hashed, so a copy of the database cannot be used to sign in. */
fun sha256(text: String): String =
    MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }

fun sameSecret(a: String, b: String): Boolean = MessageDigest.isEqual(a.toByteArray(), b.toByteArray())

private const val ITERATIONS = 210_000

fun hashPassword(password: String): String {
    val salt = ByteArray(16).also(random::nextBytes)
    val encoder = Base64.getEncoder()
    return encoder.encodeToString(salt) + ":" + encoder.encodeToString(pbkdf2(password, salt))
}

fun checkPassword(password: String, stored: String): Boolean {
    val (salt, hash) = stored.split(":").map { Base64.getDecoder().decode(it) }
    return MessageDigest.isEqual(hash, pbkdf2(password, salt))
}

private fun pbkdf2(password: String, salt: ByteArray): ByteArray =
    SecretKeyFactory.getInstance("PBKDF2WithHmacSHA512")
        .generateSecret(PBEKeySpec(password.toCharArray(), salt, ITERATIONS, 256)).encoded

/** Blocks a login for a minute after five wrong passwords in a row. */
class LoginGuard(private val now: () -> Long = System::currentTimeMillis) {
    private class Failures(val count: Int, val blockedUntil: Long)

    private val failures = ConcurrentHashMap<String, Failures>()

    fun isBlocked(key: String): Boolean = (failures[key]?.blockedUntil ?: 0) > now()

    fun failed(key: String) {
        if (failures.size > 10_000) failures.clear()
        failures.compute(key) { _, old ->
            val count = (old?.count ?: 0) + 1
            if (count >= 5) Failures(0, now() + 60_000) else Failures(count, 0)
        }
    }

    fun succeeded(key: String) {
        failures.remove(key)
    }
}
