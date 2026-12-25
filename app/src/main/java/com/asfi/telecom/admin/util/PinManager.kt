package com.asfi.telecom.admin.util

import com.asfi.telecom.admin.data.SessionPrefs
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale

/**
 * Zero-dependency salted SHA-256 PIN manager (API 16+ safe).
 * Supports two distinct roles:
 * - "owner" (Developer Master Admin): full access + system, backup, PIN & cloud controls
 * - "staff" (Shop Owner): full access to ALL shop operations, reports & Profit Vault
 */
object PinManager {
    private const val MAX_ATTEMPTS_BEFORE_LOCK = 5
    const val DEFAULT_PIN = "8090"

    fun ensureDefaultPin(prefs: SessionPrefs) {
        if (prefs.ownerPinHash.isEmpty()) {
            setOwnerPin(prefs, DEFAULT_PIN)
        }
    }

    fun isValidPinFormat(pin: String): Boolean =
        pin.length in 4..6 && pin.all { it in '0'..'9' }

    fun setOwnerPin(prefs: SessionPrefs, pin: String) {
        val salt = generateSalt()
        prefs.ownerPinSalt = salt
        prefs.ownerPinHash = hashPin(pin, salt)
    }

    fun setStaffPin(prefs: SessionPrefs, pin: String) {
        val salt = generateSalt()
        prefs.staffPinSalt = salt
        prefs.staffPinHash = hashPin(pin, salt)
    }

    fun clearStaffPin(prefs: SessionPrefs) {
        prefs.staffPinSalt = ""
        prefs.staffPinHash = ""
    }

    /**
     * Returns remaining lockout milliseconds (> 0 means locked out).
     */
    fun remainingLockoutMs(prefs: SessionPrefs): Long {
        val left = prefs.pinLockoutUntilMs - System.currentTimeMillis()
        return if (left > 0L) left else 0L
    }

    /**
     * Verifies a PIN against Master (owner) and Shop Owner (staff) hashes.
     * Returns "owner", "staff", or null on failure.
     */
    fun verifyPin(prefs: SessionPrefs, pin: String): String? {
        if (remainingLockoutMs(prefs) > 0L) return null
        val matchOwner = prefs.ownerPinHash.isNotEmpty() &&
            constantTimeEquals(hashPin(pin, prefs.ownerPinSalt), prefs.ownerPinHash)
        val matchStaff = prefs.staffPinHash.isNotEmpty() &&
            constantTimeEquals(hashPin(pin, prefs.staffPinSalt), prefs.staffPinHash)

        return when {
            matchOwner -> {
                prefs.pinFailedAttempts = 0
                prefs.pinLockoutUntilMs = 0L
                prefs.unlockedRole = "owner"
                "owner"
            }
            matchStaff -> {
                prefs.pinFailedAttempts = 0
                prefs.pinLockoutUntilMs = 0L
                prefs.unlockedRole = "staff"
                "staff"
            }
            else -> {
                val fails = prefs.pinFailedAttempts + 1
                prefs.pinFailedAttempts = fails
                if (fails >= MAX_ATTEMPTS_BEFORE_LOCK) {
                    val multiplier = 1L shl (fails - MAX_ATTEMPTS_BEFORE_LOCK).coerceAtMost(3)
                    prefs.pinLockoutUntilMs = System.currentTimeMillis() + (30_000L * multiplier)
                }
                null
            }
        }
    }

    fun lock(prefs: SessionPrefs) {
        prefs.unlockedRole = "locked"
    }

    fun shouldRelockAfterBackground(prefs: SessionPrefs): Boolean {
        if (!prefs.isPinConfigured) return true
        if (prefs.unlockedRole == "locked") return true
        val bgAt = prefs.lastBackgroundMs
        if (bgAt <= 0L) return false
        val limitMs = prefs.autoLockMinutes * 60_000L
        return System.currentTimeMillis() - bgAt >= limitMs
    }

    private fun generateSalt(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return bytesToHex(bytes)
    }

    private fun hashPin(pin: String, salt: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        val input = "$salt:$pin:asfi_telecom_v1".toByteArray(Charsets.UTF_8)
        var digest = md.digest(input)
        // Light key stretching (still instantaneous on Android 4.1.2)
        for (i in 0 until 256) {
            md.reset()
            digest = md.digest(digest + input)
        }
        return bytesToHex(digest)
    }

    private fun bytesToHex(bytes: ByteArray): String {
        val sb = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            sb.append(String.format(Locale.US, "%02x", b.toInt() and 0xFF))
        }
        return sb.toString()
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var diff = 0
        for (i in a.indices) {
            diff = diff or (a[i].code xor b[i].code)
        }
        return diff == 0
    }
}
