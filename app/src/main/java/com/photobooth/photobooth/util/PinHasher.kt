package com.photobooth.photobooth.util

import java.security.MessageDigest

/**
 * Hashes admin PINs with SHA-256 and an application salt so plain-text PINs
 * are never persisted in DataStore.
 */
object PinHasher {

    private const val APP_SALT = "photobooth_kiosk_pin_v1"
    const val DEFAULT_ADMIN_PIN = "1234"

    fun hash(pin: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = digest.digest("$APP_SALT:$pin".toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { byte -> "%02x".format(byte) }
    }

    fun verify(pin: String, expectedHash: String): Boolean {
        return hash(pin) == expectedHash
    }
}
