package com.asfi.telecom.admin.data

import android.content.Context
import android.content.SharedPreferences
import com.asfi.telecom.admin.BuildConfig

class SessionPrefs(context: Context) {
    private val sp: SharedPreferences =
        context.getSharedPreferences("asfi_admin_prefs_v1", Context.MODE_PRIVATE)

    var lang: String
        get() = sp.getString("lang", "en") ?: "en"
        set(value) = sp.edit().putString("lang", if (value == "bn") "bn" else "en").apply()

    var hideProfit: Boolean
        get() = sp.getBoolean("hide_profit", true)
        set(value) = sp.edit().putBoolean("hide_profit", value).apply()

    var idToken: String
        get() = sp.getString("fb_id_token", "") ?: ""
        set(value) = sp.edit().putString("fb_id_token", value.trim()).apply()

    var refreshToken: String
        get() = sp.getString("fb_refresh_token", "") ?: ""
        set(value) = sp.edit().putString("fb_refresh_token", value.trim()).apply()

    var userEmail: String
        get() = sp.getString("fb_user_email", "") ?: ""
        set(value) = sp.edit().putString("fb_user_email", value.trim()).apply()

    var userUid: String
        get() = sp.getString("fb_user_uid", "") ?: ""
        set(value) = sp.edit().putString("fb_user_uid", value.trim()).apply()

    var tokenExpiresAtMs: Long
        get() = sp.getLong("fb_token_exp", 0L)
        set(value) = sp.edit().putLong("fb_token_exp", value).apply()

    var lastSyncMs: Long
        get() = sp.getLong("last_sync_ms", 0L)
        set(value) = sp.edit().putLong("last_sync_ms", value).apply()

    var seededLocal: Boolean
        get() = sp.getBoolean("seeded_local_v1", false)
        set(value) = sp.edit().putBoolean("seeded_local_v1", value).apply()

    var skippedUpdateTag: String
        get() = sp.getString("skipped_update_tag", "") ?: ""
        set(value) = sp.edit().putString("skipped_update_tag", value.trim()).apply()

    var lastUpdateCheckMs: Long
        get() = sp.getLong("last_update_check_ms", 0L)
        set(value) = sp.edit().putLong("last_update_check_ms", value).apply()

    var updateEtag: String
        get() = sp.getString("update_etag", "") ?: ""
        set(value) = sp.edit().putString("update_etag", value).apply()

    var cachedReleaseJson: String
        get() = sp.getString("cached_release_json", "") ?: ""
        set(value) = sp.edit().putString("cached_release_json", value).apply()

    // Theme: "light", "dark", "system"
    var themeMode: String
        get() = sp.getString("theme_mode", "light") ?: "light"
        set(value) = sp.edit().putString("theme_mode", value).apply()

    // Dual-role PIN Lock (Salted SHA-256 hashes; never plaintext)
    var ownerPinHash: String
        get() = sp.getString("owner_pin_hash", "") ?: ""
        set(value) = sp.edit().putString("owner_pin_hash", value).apply()

    var ownerPinSalt: String
        get() = sp.getString("owner_pin_salt", "") ?: ""
        set(value) = sp.edit().putString("owner_pin_salt", value).apply()

    var staffPinHash: String
        get() = sp.getString("staff_pin_hash", "") ?: ""
        set(value) = sp.edit().putString("staff_pin_hash", value).apply()

    var staffPinSalt: String
        get() = sp.getString("staff_pin_salt", "") ?: ""
        set(value) = sp.edit().putString("staff_pin_salt", value).apply()

    var autoLockMinutes: Int
        get() = sp.getInt("auto_lock_minutes", 2)
        set(value) = sp.edit().putInt("auto_lock_minutes", value.coerceIn(0, 60)).apply()

    var pinFailedAttempts: Int
        get() = sp.getInt("pin_failed_attempts", 0)
        set(value) = sp.edit().putInt("pin_failed_attempts", value).apply()

    var pinLockoutUntilMs: Long
        get() = sp.getLong("pin_lockout_until_ms", 0L)
        set(value) = sp.edit().putLong("pin_lockout_until_ms", value).apply()

    var lastSyncError: String
        get() = sp.getString("last_sync_error", "") ?: ""
        set(value) = sp.edit().putString("last_sync_error", value).apply()

    var lastAutoSyncMs: Long
        get() = sp.getLong("last_auto_sync_ms", 0L)
        set(value) = sp.edit().putLong("last_auto_sync_ms", value).apply()

    var lastBackupMs: Long
        get() = sp.getLong("last_backup_ms", 0L)
        set(value) = sp.edit().putLong("last_backup_ms", value).apply()

    var lastBackgroundMs: Long
        get() = sp.getLong("last_background_ms", 0L)
        set(value) = sp.edit().putLong("last_background_ms", value).apply()

    var firstRunPermissionsPrompted: Boolean
        get() = sp.getBoolean("first_run_perms_prompted_v1", false)
        set(value) = sp.edit().putBoolean("first_run_perms_prompted_v1", value).apply()

    // Scanner camera facing preference: false = Rear (sharper for older tablets), true = Front
    var scannerUseFrontCamera: Boolean
        get() = sp.getBoolean("scanner_use_front_camera", false)
        set(value) = sp.edit().putBoolean("scanner_use_front_camera", value).apply()

    val isPinConfigured: Boolean
        get() = ownerPinHash.isNotEmpty()

    // In-memory active role (never persisted unlocked across cold starts)
    // "locked", "staff" (Shop Owner — full shop access), "owner" (Developer Master — full + system tools)
    @Volatile
    var unlockedRole: String = "locked"

    val isMasterMode: Boolean
        get() = unlockedRole == "owner"

    val isCloudSignedIn: Boolean
        get() = idToken.isNotEmpty() || refreshToken.isNotEmpty()

    // Shop Owner (staff role) sees all shop reports; Master also sees system controls.
    val isOwnerMode: Boolean
        get() = true

    val isCloudOwnerAccount: Boolean
        get() = !isCloudSignedIn || userEmail.equals(BuildConfig.BOOTSTRAPPED_OWNER_EMAIL, ignoreCase = true)

    fun effectiveEmail(): String =
        if (userEmail.isNotEmpty()) userEmail else BuildConfig.BOOTSTRAPPED_OWNER_EMAIL

    fun clearSession() {
        sp.edit()
            .remove("fb_id_token")
            .remove("fb_refresh_token")
            .remove("fb_user_email")
            .remove("fb_user_uid")
            .remove("fb_token_exp")
            .apply()
    }
}
