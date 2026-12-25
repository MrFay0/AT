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

    val isCloudSignedIn: Boolean
        get() = idToken.isNotEmpty() || refreshToken.isNotEmpty()

    val isOwnerMode: Boolean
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
