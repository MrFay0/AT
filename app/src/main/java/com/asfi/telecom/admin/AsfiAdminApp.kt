package com.asfi.telecom.admin

import android.app.Application
import android.content.Context
import android.graphics.Typeface
import com.asfi.telecom.admin.data.AsfiDbHelper
import com.asfi.telecom.admin.data.SessionPrefs
import com.asfi.telecom.admin.net.AutoSyncManager
import com.asfi.telecom.admin.net.FirestoreRestClient
import com.asfi.telecom.admin.ui.UiColors
import com.asfi.telecom.admin.util.PinManager

object AppFonts {
    var display: Typeface = Typeface.DEFAULT_BOLD
        private set
    var body: Typeface = Typeface.DEFAULT
        private set
    var mono: Typeface = Typeface.MONOSPACE
        private set
    var bangla: Typeface = Typeface.DEFAULT
        private set

    fun init(context: Context) {
        display = loadSafe(context, "fonts/plus_jakarta_sans.ttf", Typeface.DEFAULT_BOLD)
        body = loadSafe(context, "fonts/public_sans.ttf", Typeface.DEFAULT)
        mono = loadSafe(context, "fonts/jetbrains_mono.ttf", Typeface.MONOSPACE)
        bangla = loadSafe(context, "fonts/hind_siliguri.ttf", Typeface.DEFAULT)
    }

    private fun loadSafe(context: Context, path: String, fallback: Typeface): Typeface {
        return try {
            Typeface.createFromAsset(context.assets, path)
        } catch (_: Throwable) {
            fallback
        }
    }

    fun forLang(lang: String, isDisplay: Boolean = false): Typeface {
        return if (lang == "bn") bangla else if (isDisplay) display else body
    }
}

class AsfiAdminApp : Application() {
    lateinit var db: AsfiDbHelper
        private set
    lateinit var prefs: SessionPrefs
        private set
    lateinit var cloud: FirestoreRestClient
        private set
    lateinit var autoSync: AutoSyncManager
        private set

    override fun onCreate() {
        super.onCreate()
        AppFonts.init(this)
        prefs = SessionPrefs(this)
        PinManager.ensureDefaultPin(prefs)
        UiColors.applyTheme(UiColors.resolveDarkMode(this, prefs.themeMode))
        db = AsfiDbHelper(this)
        cloud = FirestoreRestClient(prefs, db)
        autoSync = AutoSyncManager(this, prefs, db, cloud)
    }
}
