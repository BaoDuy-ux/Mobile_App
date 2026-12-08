package com.example.agriculture_management.core

import java.security.MessageDigest
import java.security.SecureRandom

object PasswordHasher {
    private val random = SecureRandom()

    fun hash(password: String): String {
        val salt = ByteArray(16)
        random.nextBytes(salt)
        val saltHex = salt.toHex()
        val digestHex = sha256Hex(saltHex, password)
        return "$saltHex:$digestHex"
    }

    fun verify(password: String, storedHash: String): Boolean {
        if (storedHash.isBlank()) return false
        val parts = storedHash.split(':', limit = 2)
        if (parts.size != 2) return false
        val expected = sha256Hex(parts[0], password)
        return MessageDigest.isEqual(expected.toByteArray(Charsets.UTF_8), parts[1].toByteArray(Charsets.UTF_8))
    }

    private fun sha256Hex(saltHex: String, password: String): String {
        val bytes = MessageDigest.getInstance("SHA-256")
            .digest("$saltHex:$password".toByteArray(Charsets.UTF_8))
        return bytes.toHex()
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
}
