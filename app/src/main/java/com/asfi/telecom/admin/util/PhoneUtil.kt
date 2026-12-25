package com.asfi.telecom.admin.util

import java.util.Locale

/**
 * Normalizes Bangladeshi & international phone numbers so Sales, Dues, and Repairs
 * merge reliably into unified Customer Profiles.
 */
object PhoneUtil {
    fun normalizePhone(raw: String?): String {
        val digits = (raw ?: "").filter { it in '0'..'9' }
        if (digits.isEmpty()) return ""
        return when {
            digits.startsWith("8801") && digits.length == 13 -> digits.substring(2) // 01XXXXXXXXX
            digits.startsWith("008801") && digits.length == 15 -> digits.substring(4)
            digits.startsWith("1") && digits.length == 10 -> "0$digits"
            else -> digits
        }
    }

    fun isMeaningfulPhone(raw: String?): Boolean {
        val norm = normalizePhone(raw)
        return norm.length >= 6
    }

    fun formatDisplay(raw: String?): String {
        val norm = normalizePhone(raw)
        return if (norm.length == 11 && norm.startsWith("01")) {
            "${norm.substring(0, 5)}-${norm.substring(5)}"
        } else {
            (raw ?: "").trim()
        }
    }

    fun customerDocId(rawPhone: String?): String {
        val norm = normalizePhone(rawPhone)
        return if (norm.isNotEmpty()) "cust_$norm" else ""
    }

    fun normalizeKey(raw: String?): String =
        normalizePhone(raw).lowercase(Locale.US)
}
