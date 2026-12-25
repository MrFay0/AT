package com.asfi.telecom.admin

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.asfi.telecom.admin.net.AutoSyncManager
import com.asfi.telecom.admin.ui.AppIconView
import com.asfi.telecom.admin.ui.BarcodeScannerActivity
import com.asfi.telecom.admin.ui.CashClosingScreen
import com.asfi.telecom.admin.ui.CatalogOrdersScreen
import com.asfi.telecom.admin.ui.CloudSyncDialog
import com.asfi.telecom.admin.ui.CustomersScreen
import com.asfi.telecom.admin.ui.DuesScreen
import com.asfi.telecom.admin.ui.ExpensesScreen
import com.asfi.telecom.admin.ui.FlexiloadScreen
import com.asfi.telecom.admin.ui.InventoryScreen
import com.asfi.telecom.admin.ui.OffersDealsScreen
import com.asfi.telecom.admin.ui.OverviewScreen
import com.asfi.telecom.admin.ui.PinLockView
import com.asfi.telecom.admin.ui.RestockBarcodesScreen
import com.asfi.telecom.admin.ui.SalesPosScreen
import com.asfi.telecom.admin.ui.SettingsScreen
import com.asfi.telecom.admin.ui.StaffAccessScreen
import com.asfi.telecom.admin.ui.UiColors
import com.asfi.telecom.admin.ui.UiKit
import com.asfi.telecom.admin.ui.UpdateDialog
import com.asfi.telecom.admin.ui.addSpace
import com.asfi.telecom.admin.ui.dp
import com.asfi.telecom.admin.ui.gradientBg
import com.asfi.telecom.admin.ui.roundedBg
import com.asfi.telecom.admin.ui.setCompatBackground
import com.asfi.telecom.admin.util.I18n
import com.asfi.telecom.admin.util.PinManager

class MainActivity : Activity() {
    companion object {
        private const val REQ_SCAN_QUICK = 9101
        private const val REQ_SCAN_POS = 9102
        private const val REQ_SCAN_RESTOCK = 9103
        private const val REQ_SCAN_INVENTORY = 9104
        private const val REQ_FIRST_RUN_PERMS = 9201
        private const val REQ_PICK_IMAGE = 9301
    }

    private lateinit var app: AsfiAdminApp
    private var activeTab = "overview"
    private var chainUnknownAppsAfterPerm = false
    private var imagePickCallback: ((Uri?) -> Unit)? = null

    private lateinit var outerFrame: FrameLayout
    private lateinit var appShell: LinearLayout
    private lateinit var headerContainer: LinearLayout
    private lateinit var bodyRow: LinearLayout
    private lateinit var railContainer: LinearLayout
    private lateinit var contentContainer: FrameLayout
    private lateinit var bottomNavContainer: LinearLayout
    private lateinit var bottomDivider: View

    private lateinit var overviewScreen: OverviewScreen
    private lateinit var inventoryScreen: InventoryScreen
    private lateinit var salesScreen: SalesPosScreen
    private lateinit var duesScreen: DuesScreen
    private lateinit var customersScreen: CustomersScreen
    private lateinit var expensesScreen: ExpensesScreen
    private lateinit var flexiloadScreen: FlexiloadScreen
    private lateinit var closingScreen: CashClosingScreen
    private lateinit var catalogScreen: CatalogOrdersScreen
    private lateinit var restockScreen: RestockBarcodesScreen
    private lateinit var offersScreen: OffersDealsScreen
    private lateinit var staffScreen: StaffAccessScreen
    private lateinit var settingsScreen: SettingsScreen

    private var lastTopInset = 0
    private var lastBottomInset = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        app = application as AsfiAdminApp
        PinManager.ensureDefaultPin(app.prefs)
        UiColors.applyTheme(UiColors.resolveDarkMode(this, app.prefs.themeMode))

        if (!app.prefs.seededLocal) {
            app.db.seedStarterIfEmpty(queueSync = false)
            app.prefs.seededLocal = true
        }

        val navigate: (String) -> Unit = { tab ->
            activeTab = tab
            renderAll()
        }
        val refresh: () -> Unit = { renderAll() }

        overviewScreen = OverviewScreen(this, app.db, app.prefs, navigate, refresh) {
            launchScanner(REQ_SCAN_QUICK, I18n.pick(app.prefs.lang, "Scan Barcode", "বারকোড স্ক্যান"))
        }
        inventoryScreen = InventoryScreen(
            this, app.db, app.prefs, refresh,
            onOpenScanner = { launchScanner(REQ_SCAN_INVENTORY, I18n.pick(app.prefs.lang, "Scan Stock Item", "স্টক আইটেম স্ক্যান")) },
            onSellProduct = { product ->
                activeTab = "sales"
                salesScreen.addExternalProduct(product)
            },
            onPickImage = ::launchImagePicker,
            onPrintA4ForProduct = { product ->
                val defaultCopies = maxOf(1, minOf(6, product.stock.coerceAtLeast(1)))
                restockScreen.queueAndOpenSheet(listOf(product to defaultCopies))
                activeTab = "restock"
                renderAll()
            }
        )
        salesScreen = SalesPosScreen(this, app.db, app.prefs, refresh) {
            launchScanner(REQ_SCAN_POS, I18n.pick(app.prefs.lang, "Scan for POS", "POS এর জন্য স্ক্যান"))
        }
        duesScreen = DuesScreen(this, app.db, app.prefs, refresh)
        customersScreen = CustomersScreen(this, app.db, app.prefs, refresh) {
            activeTab = "dues"
            renderAll()
        }
        expensesScreen = ExpensesScreen(this, app.db, app.prefs, refresh)
        flexiloadScreen = FlexiloadScreen(this, app.db, app.prefs, refresh)
        closingScreen = CashClosingScreen(this, app.db, app.prefs, refresh)
        catalogScreen = CatalogOrdersScreen(this, app.db, app.prefs, refresh, ::launchImagePicker)
        restockScreen = RestockBarcodesScreen(
            this, app.db, app.prefs, refresh,
            onOpenScanner = { launchScanner(REQ_SCAN_RESTOCK, I18n.pick(app.prefs.lang, "Scan for Restock", "রিস্টকের জন্য স্ক্যান")) },
            onPickImage = ::launchImagePicker
        )
        offersScreen = OffersDealsScreen(this, app.db, app.prefs, refresh)
        staffScreen = StaffAccessScreen(this, app.db, app.prefs, refresh)
        settingsScreen = SettingsScreen(
            activity = this,
            db = app.db,
            prefs = app.prefs,
            onThemeChanged = { renderAll() },
            onLockNow = {
                PinManager.lock(app.prefs)
                renderLockOrApp()
            },
            onDataChanged = refresh
        )

        outerFrame = FrameLayout(this)

        appShell = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(UiColors.CANVAS)
        }

        headerContainer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        bodyRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        railContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        contentContainer = FrameLayout(this)

        bodyRow.addView(railContainer, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT))
        bodyRow.addView(contentContainer, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))

        bottomDivider = View(this)
        bottomNavContainer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        appShell.addView(headerContainer, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        appShell.addView(View(this).apply {
            setBackgroundColor(UiColors.GOLD)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(2))
        })
        appShell.addView(bodyRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        appShell.addView(bottomDivider, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)))
        appShell.addView(bottomNavContainer, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        if (Build.VERSION.SDK_INT >= 20) {
            outerFrame.setOnApplyWindowInsetsListener { _, insets ->
                lastTopInset = getTopInset(insets)
                lastBottomInset = getBottomInset(insets)
                applyInsets()
                insets
            }
        } else {
            applyInsets()
        }

        setContentView(outerFrame)

        app.autoSync.onStateChanged = { _, dataChanged ->
            if (!isFinishing && app.prefs.unlockedRole != "locked") {
                if (dataChanged) renderAll() else renderHeader(currentWidthDp())
            }
        }

        // Require PIN on every cold start
        PinManager.lock(app.prefs)
        renderLockOrApp()
    }

    override fun onResume() {
        super.onResume()
        if (PinManager.shouldRelockAfterBackground(app.prefs) && app.prefs.unlockedRole != "locked") {
            PinManager.lock(app.prefs)
            app.autoSync.stopForegroundLoop()
            renderLockOrApp()
        } else if (app.prefs.unlockedRole != "locked") {
            app.autoSync.startForegroundLoop()
            app.autoSync.syncOnLaunchIfNeeded()
        }
    }

    override fun onPause() {
        super.onPause()
        app.autoSync.stopForegroundLoop()
    }

    override fun onStop() {
        super.onStop()
        app.prefs.lastBackgroundMs = System.currentTimeMillis()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        UiColors.applyTheme(UiColors.resolveDarkMode(this, app.prefs.themeMode))
        renderLockOrApp()
    }

    private fun currentWidthDp(): Int {
        val dm = resources.displayMetrics
        return if (dm.density > 0f) (dm.widthPixels / dm.density).toInt() else 360
    }

    private fun applyInsets() {
        headerContainer.setPadding(dp(12), lastTopInset + dp(10), dp(10), dp(10))
        bottomNavContainer.setPadding(dp(6), dp(6), dp(6), lastBottomInset + dp(6))
    }

    @Suppress("DEPRECATION")
    private fun getTopInset(insets: WindowInsets): Int =
        if (Build.VERSION.SDK_INT >= 30) {
            insets.getInsets(WindowInsets.Type.statusBars() or WindowInsets.Type.displayCutout()).top
        } else insets.systemWindowInsetTop

    @Suppress("DEPRECATION")
    private fun getBottomInset(insets: WindowInsets): Int =
        if (Build.VERSION.SDK_INT >= 30) {
            insets.getInsets(WindowInsets.Type.navigationBars()).bottom
        } else insets.systemWindowInsetBottom

    private fun renderLockOrApp() {
        outerFrame.removeAllViews()
        if (app.prefs.unlockedRole == "locked") {
            app.autoSync.stopForegroundLoop()
            val lockView = PinLockView(this, app.prefs) {
                app.prefs.lastBackgroundMs = System.currentTimeMillis()
                renderLockOrApp()
                // Run silent update check & live always-online cloud sync only AFTER unlock & first frame
                UpdateDialog.checkSilentlyOnLaunch(this, app.prefs)
                app.autoSync.startForegroundLoop()
                app.autoSync.syncOnLaunchIfNeeded()
                outerFrame.postDelayed({
                    if (!isFinishing && app.prefs.unlockedRole != "locked") {
                        maybePromptFirstRunPermissions()
                    }
                }, 400L)
            }.build()
            outerFrame.addView(lockView, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        } else {
            outerFrame.addView(appShell, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            applyInsets()
            renderAll()
        }
    }

    private fun renderAll() {
        if (app.prefs.unlockedRole == "locked") {
            renderLockOrApp()
            return
        }
        appShell.setBackgroundColor(UiColors.CANVAS)
        headerContainer.setCompatBackground(gradientBg(this, UiColors.NAVY_DEEP, UiColors.NAVY_SURFACE, 0))
        bottomDivider.setBackgroundColor(UiColors.BORDER)
        bottomNavContainer.setBackgroundColor(UiColors.WHITE)
        railContainer.setBackgroundColor(UiColors.WHITE)

        val widthDp = currentWidthDp()
        val useRail = widthDp >= 600
        val expandedRail = widthDp >= 840

        renderHeader(widthDp)
        renderContent(widthDp)
        if (useRail) {
            railContainer.visibility = View.VISIBLE
            bottomNavContainer.visibility = View.GONE
            bottomDivider.visibility = View.GONE
            renderNavigationRail(expandedRail)
        } else {
            railContainer.visibility = View.GONE
            bottomNavContainer.visibility = View.VISIBLE
            bottomDivider.visibility = View.VISIBLE
            renderBottomNav()
        }
    }

    private fun renderHeader(widthDp: Int) {
        val lang = app.prefs.lang
        headerContainer.removeAllViews()

        val icon = ImageView(this).apply {
            setImageResource(R.mipmap.ic_launcher)
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(34)).apply { rightMargin = dp(10) }
        }
        headerContainer.addView(icon)

        val titleBox = UiKit.vBox(this)
        titleBox.addView(UiKit.text(this, I18n.pick(lang, "Asfi Telecom", "আসফি টেলিকম"), 15.5f, Color.WHITE, bold = true, lang = lang, maxLines = 1))
        val pending = app.db.pendingSyncCount()
        val sub = when {
            app.autoSync.state == AutoSyncManager.SyncState.SYNCING -> I18n.pick(lang, "Syncing...", "সিঙ্ক হচ্ছে...")
            app.autoSync.state == AutoSyncManager.SyncState.OFFLINE -> I18n.pick(lang, "Offline · $pending queued", "অফলাইন · $pending বাকি")
            app.autoSync.state == AutoSyncManager.SyncState.ERROR -> I18n.pick(lang, "Sync issue · tap icon", "সিঙ্ক সমস্যা")
            !app.prefs.isCloudSignedIn && pending > 0 -> I18n.pick(lang, "$pending local only", "$pending অফলাইনে")
            !app.prefs.isCloudSignedIn -> I18n.pick(lang, "Catalog Online", "ক্যাটালগ অনলাইন")
            pending > 0 -> I18n.pick(lang, "Online · $pending uploading", "অনলাইন · $pending আপলোড হচ্ছে")
            else -> I18n.pick(lang, "Always Online", "সবসময় অনলাইন")
        }
        titleBox.addView(UiKit.text(this, sub, 10.5f, UiColors.GOLD, lang = lang, maxLines = 1))
        headerContainer.addView(titleBox, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        // Theme toggle button (visible directly on wider phones/tablets; also inside Settings & More)
        if (widthDp >= 410) {
            val themeBtn = AppIconView(this, if (UiColors.isDark) "sun" else "moon", UiColors.GOLD).apply {
                setCompatBackground(roundedBg(this@MainActivity, UiColors.NAVY_SURFACE, 0, 0, 10))
                setPadding(dp(11), dp(11), dp(11), dp(11))
                layoutParams = LinearLayout.LayoutParams(dp(44), dp(44)).apply { rightMargin = dp(6) }
                isClickable = true
                contentDescription = I18n.pick(lang, "Toggle Theme", "থিম পরিবর্তন")
                setOnClickListener { toggleThemeQuick() }
            }
            headerContainer.addView(themeBtn)
        }

        // Quick Barcode Scanner icon button
        val scanBtn = AppIconView(this, "barcode", Color.WHITE, UiColors.GOLD).apply {
            setCompatBackground(roundedBg(this@MainActivity, UiColors.NAVY_SURFACE, UiColors.GOLD, 1, 10))
            setPadding(dp(10), dp(10), dp(10), dp(10))
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(44)).apply { rightMargin = dp(6) }
            isClickable = true
            contentDescription = I18n.pick(lang, "Scan Barcode", "বারকোড স্ক্যান")
            setOnClickListener {
                launchScanner(REQ_SCAN_QUICK, I18n.pick(lang, "Scan Barcode", "বারকোড স্ক্যান"))
            }
        }
        headerContainer.addView(scanBtn)

        // Cloud Sync icon button
        val syncColor = when (app.autoSync.state) {
            AutoSyncManager.SyncState.SYNCING -> Color.parseColor("#60A5FA")
            AutoSyncManager.SyncState.ERROR -> Color.parseColor("#FCA5A5")
            AutoSyncManager.SyncState.IDLE -> Color.parseColor("#6EE7B7")
            else -> UiColors.GOLD
        }
        val syncBtn = AppIconView(this, "sync", syncColor).apply {
            setCompatBackground(roundedBg(this@MainActivity, UiColors.NAVY_SURFACE, 0, 0, 10))
            setPadding(dp(11), dp(11), dp(11), dp(11))
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(44)).apply { rightMargin = dp(6) }
            isClickable = true
            contentDescription = I18n.pick(lang, "Cloud Sync", "ক্লাউড সিঙ্ক")
            setOnClickListener {
                CloudSyncDialog.show(this@MainActivity, app.prefs, app.db, app.autoSync) { renderAll() }
            }
        }
        headerContainer.addView(syncBtn)

        // Language Toggle pill
        val langBtn = TextView(this).apply {
            text = if (lang == "bn") "EN" else "বাং"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(UiColors.GOLD_FG)
            typeface = AppFonts.display
            paint.isFakeBoldText = true
            setCompatBackground(roundedBg(this@MainActivity, UiColors.GOLD, 0, 0, 10))
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(44))
            isClickable = true
            setOnClickListener {
                app.prefs.lang = if (lang == "bn") "en" else "bn"
                renderAll()
            }
        }
        headerContainer.addView(langBtn)
    }

    private fun toggleThemeQuick() {
        val next = if (UiColors.isDark) "light" else "dark"
        app.prefs.themeMode = next
        UiColors.applyTheme(next == "dark")
        renderAll()
    }

    private fun renderContent(widthDp: Int) {
        contentContainer.removeAllViews()
        val isWideSplit = widthDp >= 700
        val inner: View = when (activeTab) {
            "overview" -> overviewScreen.build()
            "inventory" -> inventoryScreen.build()
            "sales" -> salesScreen.build()
            "dues" -> duesScreen.build()
            "customers" -> customersScreen.build(isWideSplit = isWideSplit)
            "expenses" -> expensesScreen.build()
            "flexiload" -> flexiloadScreen.build()
            "closing" -> closingScreen.build()
            "catalog" -> catalogScreen.build()
            "restock" -> restockScreen.build()
            "offers" -> offersScreen.build()
            "staff" -> staffScreen.build()
            "settings" -> settingsScreen.build()
            else -> overviewScreen.build()
        }
        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = true
            addView(inner)
        }
        contentContainer.addView(scroll, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    /** Adaptive vertical NavigationRail for Landscape Phones & Tablets (width >= 600dp). */
    private fun renderNavigationRail(expanded: Boolean) {
        val lang = app.prefs.lang
        railContainer.removeAllViews()
        val railW = if (expanded) dp(172) else dp(74)
        railContainer.layoutParams = LinearLayout.LayoutParams(railW, ViewGroup.LayoutParams.MATCH_PARENT)
        railContainer.setCompatBackground(roundedBg(this, UiColors.WHITE, UiColors.BORDER, 1, 0))

        val items = mutableListOf(
            Triple("overview", I18n.pick(lang, "Home", "হোম"), "home"),
            Triple("inventory", I18n.pick(lang, "Stock", "স্টক"), "box"),
            Triple("sales", I18n.pick(lang, "POS", "বিক্রয়"), "bag"),
            Triple("dues", I18n.pick(lang, "Dues", "বাকি"), "wallet"),
            Triple("customers", I18n.pick(lang, "Customers", "ক্রেতা"), "person"),
            Triple("restock", I18n.pick(lang, "Labels PDF", "লেবেল PDF"), "pdf"),
            Triple("expenses", I18n.pick(lang, "Expenses", "খরচ"), "cash"),
            Triple("flexiload", I18n.pick(lang, "Flexiload", "ফ্লেক্সিলোড"), "phone"),
            Triple("closing", I18n.pick(lang, "Closing", "ক্লোজিং"), "chart"),
            Triple("catalog", I18n.pick(lang, "Repairs", "সার্ভিসিং"), "wrench"),
            Triple("offers", I18n.pick(lang, "Offers", "অফার"), "tag"),
            Triple("settings", I18n.pick(lang, "Settings", "সেটিংস"), "shield")
        )
        if (app.prefs.isMasterMode) {
            items.add(Triple("staff", I18n.pick(lang, "Staff", "স্টাফ"), "users"))
        }

        val railScroll = ScrollView(this).apply { isVerticalScrollBarEnabled = false }
        val railList = UiKit.vBox(this, 6)

        for ((id, lbl, iconKind) in items) {
            val active = activeTab == id
            val row = LinearLayout(this).apply {
                orientation = if (expanded) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
                gravity = if (expanded) Gravity.CENTER_VERTICAL else Gravity.CENTER
                minimumHeight = dp(48)
                setPadding(dp(8), dp(7), dp(8), dp(7))
                setCompatBackground(
                    roundedBg(
                        this@MainActivity,
                        if (active) UiColors.GOLD_SOFT else Color.TRANSPARENT,
                        0, 0, 12
                    )
                )
                isClickable = true
                setOnClickListener {
                    activeTab = id
                    renderAll()
                }
            }
            val iconColor = if (active) UiColors.GOLD_FG else UiColors.TEXT_MUTED
            row.addView(AppIconView(this, iconKind, iconColor).apply {
                layoutParams = LinearLayout.LayoutParams(dp(20), dp(20)).apply {
                    if (expanded) rightMargin = dp(10)
                }
            })
            row.addView(
                UiKit.text(
                    this, lbl, if (expanded) 12.5f else 9.5f,
                    if (active) UiColors.GOLD_FG else UiColors.TEXT_SECONDARY,
                    bold = active, lang = lang, maxLines = 1
                ).apply {
                    gravity = if (expanded) Gravity.START else Gravity.CENTER
                    if (!expanded) setPadding(0, dp(2), 0, 0)
                }
            )
            railList.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(2)
            })
        }
        // Bottom quick Lock button on rail
        railList.addView(UiKit.divider(this, 4))
        val lockBtn = LinearLayout(this).apply {
            orientation = if (expanded) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
            gravity = if (expanded) Gravity.CENTER_VERTICAL else Gravity.CENTER
            minimumHeight = dp(46)
            setPadding(dp(8), dp(6), dp(8), dp(6))
            isClickable = true
            setOnClickListener {
                PinManager.lock(app.prefs)
                renderLockOrApp()
            }
            addView(AppIconView(this@MainActivity, "lock", UiColors.RED).apply {
                layoutParams = LinearLayout.LayoutParams(dp(18), dp(18)).apply { if (expanded) rightMargin = dp(10) }
            })
            addView(UiKit.text(this@MainActivity, I18n.pick(lang, "Lock", "লক"), if (expanded) 12f else 9.5f, UiColors.RED, bold = true, lang = lang))
        }
        railList.addView(lockBtn)

        railScroll.addView(railList)
        railContainer.addView(railScroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    private fun renderBottomNav() {
        val lang = app.prefs.lang
        bottomNavContainer.removeAllViews()
        val moreIds = setOf("customers", "restock", "expenses", "flexiload", "closing", "catalog", "offers", "staff", "settings")
        val items = listOf(
            Triple("overview", I18n.pick(lang, "Home", "হোম"), "home"),
            Triple("inventory", I18n.pick(lang, "Stock", "স্টক"), "box"),
            Triple("sales", I18n.pick(lang, "POS", "বিক্রয়"), "bag"),
            Triple("dues", I18n.pick(lang, "Dues", "বাকি"), "wallet"),
            Triple("more", I18n.pick(lang, "More", "আরও"), "more")
        )
        for ((id, lbl, iconKind) in items) {
            val active = if (id == "more") activeTab in moreIds else activeTab == id
            val tabBox = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                minimumHeight = dp(54)
                setPadding(dp(2), dp(5), dp(2), dp(5))
                isClickable = true
                setOnClickListener {
                    if (id == "more") showMoreMenu(lang)
                    else { activeTab = id; renderAll() }
                }
            }
            val pill = FrameLayout(this).apply {
                if (active) {
                    setCompatBackground(roundedBg(this@MainActivity, UiColors.GOLD_SOFT, 0, 0, 14))
                }
                layoutParams = LinearLayout.LayoutParams(dp(48), dp(28))
            }
            val icon = AppIconView(this, iconKind, if (active) (if (UiColors.isDark) UiColors.GOLD else UiColors.NAVY) else UiColors.TEXT_MUTED).apply {
                layoutParams = FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER)
            }
            pill.addView(icon)
            tabBox.addView(pill)
            tabBox.addView(
                UiKit.text(this, lbl, 10.5f, if (active) UiColors.NAVY else UiColors.TEXT_MUTED, bold = active, lang = lang).apply {
                    gravity = Gravity.CENTER
                    setPadding(0, dp(2), 0, 0)
                }
            )
            bottomNavContainer.addView(tabBox, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
    }

    /** Clean 2-column themed visual tool launcher dialog. */
    private fun showMoreMenu(lang: String) {
        val entries = mutableListOf(
            Triple("customers", I18n.pick(lang, "Customers", "ক্রেতা তালিকা"), "person"),
            Triple("restock", I18n.pick(lang, "Restock & PDF", "রিস্টক ও PDF"), "pdf"),
            Triple("expenses", I18n.pick(lang, "Expenses", "খরচের হিসাব"), "cash"),
            Triple("flexiload", I18n.pick(lang, "Flexiload", "ফ্লেক্সিলোড"), "phone"),
            Triple("closing", I18n.pick(lang, "Cash Closing", "ক্যাশ ক্লোজিং"), "chart"),
            Triple("catalog", I18n.pick(lang, "Orders & Repairs", "অর্ডার ও সার্ভিসিং"), "wrench"),
            Triple("offers", I18n.pick(lang, "Deals & Coupons", "অফার ও কুপন"), "tag"),
            Triple("settings", I18n.pick(lang, "Settings & PIN", "সেটিংস ও পিন"), "shield"),
            Triple("theme", if (UiColors.isDark) I18n.pick(lang, "Light Mode", "লাইট মোড") else I18n.pick(lang, "Dark Mode", "ডার্ক মোড"), if (UiColors.isDark) "sun" else "moon"),
            Triple("lock", I18n.pick(lang, "Lock App", "অ্যাপ লক"), "lock")
        )
        if (app.prefs.isMasterMode) {
            entries.add(Triple("staff", I18n.pick(lang, "Staff Access", "স্টাফ অ্যাক্সেস"), "users"))
        }
        entries.add(Triple("cloud", I18n.pick(lang, "Cloud Sync", "ক্লাউড সিঙ্ক"), "sync"))
        entries.add(Triple("update", I18n.pick(lang, "Updates (v${BuildConfig.VERSION_NAME})", "আপডেট (v${BuildConfig.VERSION_NAME})"), "backup"))

        val container = UiKit.vBox(this, 2)
        var dlgRef: android.app.Dialog? = null
        var i = 0
        while (i < entries.size) {
            val row = UiKit.hBox(this)
            for (col in 0..1) {
                if (i + col < entries.size) {
                    val (id, label, iconKind) = entries[i + col]
                    val active = activeTab == id
                    val tile = UiKit.vBox(this, 11).apply {
                        gravity = Gravity.CENTER
                        setCompatBackground(
                            roundedBg(
                                this@MainActivity,
                                if (active) UiColors.GOLD_SOFT else UiColors.MUTED_BG,
                                if (active) UiColors.GOLD else UiColors.BORDER,
                                1, 14
                            )
                        )
                        minimumHeight = dp(70)
                        isClickable = true
                        setOnClickListener {
                            dlgRef?.dismiss()
                            when (id) {
                                "cloud" -> CloudSyncDialog.show(this@MainActivity, app.prefs, app.db, app.autoSync) { renderAll() }
                                "update" -> UpdateDialog.checkInteractive(this@MainActivity, app.prefs)
                                "theme" -> toggleThemeQuick()
                                "lock" -> {
                                    PinManager.lock(app.prefs)
                                    renderLockOrApp()
                                }
                                else -> {
                                    activeTab = id
                                    renderAll()
                                }
                            }
                        }
                        val icCol = if (id == "lock") UiColors.RED else if (active) UiColors.GOLD_FG else UiColors.NAVY
                        addView(AppIconView(this@MainActivity, iconKind, icCol, UiColors.RED).apply {
                            layoutParams = LinearLayout.LayoutParams(dp(22), dp(22))
                        })
                        addView(View(this@MainActivity), LinearLayout.LayoutParams(1, dp(5)))
                        addView(UiKit.text(this@MainActivity, label, 11.5f, if (id == "lock") UiColors.RED else if (active) UiColors.GOLD_FG else UiColors.NAVY, bold = true, lang = lang).apply { gravity = Gravity.CENTER })
                    }
                    row.addView(tile, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (col == 0) rightMargin = dp(8)
                    })
                } else {
                    row.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
                }
            }
            container.addView(row)
            container.addView(View(this), LinearLayout.LayoutParams(1, dp(8)))
            i += 2
        }

        dlgRef = UiKit.showThemedDialog(
            context = this,
            title = I18n.pick(lang, "More Tools", "আরও টুলস"),
            bodyView = ScrollView(this).apply { addView(container) },
            negativeLabel = I18n.pick(lang, "Close", "বন্ধ"),
            lang = lang
        )
    }

    private fun launchScanner(requestCode: Int, title: String) {
        val intent = Intent(this, BarcodeScannerActivity::class.java)
            .putExtra(BarcodeScannerActivity.EXTRA_TITLE, title)
        startActivityForResult(intent, requestCode)
    }

    @Suppress("DEPRECATION")
    private fun launchImagePicker(onPicked: (Uri?) -> Unit) {
        imagePickCallback = onPicked
        try {
            val pickIntent = Intent(Intent.ACTION_GET_CONTENT).apply {
                type = "image/*"
                addCategory(Intent.CATEGORY_OPENABLE)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(
                pickIntent,
                I18n.pick(app.prefs.lang, "Choose Product Photo", "পণ্যের ছবি বাছুন")
            )
            startActivityForResult(chooser, REQ_PICK_IMAGE)
        } catch (_: Exception) {
            imagePickCallback = null
            UiKit.toast(this, I18n.pick(app.prefs.lang, "No photo picker app found.", "ছবি বাছাইয়ের অ্যাপ পাওয়া যায়নি।"))
            onPicked(null)
        }
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_PICK_IMAGE) {
            val cb = imagePickCallback
            imagePickCallback = null
            val uri = if (resultCode == RESULT_OK) data?.data else null
            cb?.invoke(uri)
            return
        }
        if (resultCode != RESULT_OK || data == null) return
        val code = data.getStringExtra(BarcodeScannerActivity.EXTRA_SCANNED_CODE)?.trim() ?: return
        if (code.isEmpty()) return

        when (requestCode) {
            REQ_SCAN_POS -> {
                activeTab = "sales"
                salesScreen.handleScannedCode(code)
            }
            REQ_SCAN_INVENTORY -> {
                activeTab = "inventory"
                inventoryScreen.handleScannedCode(code)
            }
            REQ_SCAN_RESTOCK -> {
                activeTab = "restock"
                restockScreen.handleScannedCode(code)
            }
            REQ_SCAN_QUICK -> {
                val matched = salesScreen.handleScannedCode(code)
                if (matched) {
                    activeTab = "sales"
                    renderAll()
                } else {
                    val lang = app.prefs.lang
                    UiKit.showThemedDialog(
                        context = this,
                        title = I18n.pick(lang, "Scanned: $code", "স্ক্যান: $code"),
                        message = I18n.pick(
                            lang,
                            "No product matches this barcode yet. Add it to Inventory or search in POS?",
                            "এই বারকোড দিয়ে কোনো পণ্য নেই। ইনভেন্টরিতে যোগ করবেন?"
                        ),
                        positiveLabel = I18n.pick(lang, "Add to Stock", "স্টকে যোগ"),
                        negativeLabel = I18n.pick(lang, "Search POS", "POS এ খুঁজুন"),
                        lang = lang,
                        onPositive = {
                            activeTab = "inventory"
                            inventoryScreen.handleScannedCode(code)
                        },
                        onNegative = {
                            activeTab = "sales"
                            renderAll()
                        }
                    )
                }
            }
        }
    }

    private fun needsCameraPermission(): Boolean =
        Build.VERSION.SDK_INT >= 23 &&
            checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED

    private fun needsUnknownAppsPermission(): Boolean =
        Build.VERSION.SDK_INT >= 26 && !packageManager.canRequestPackageInstalls()

    private fun maybePromptFirstRunPermissions() {
        if (app.prefs.firstRunPermissionsPrompted) return
        val askCamera = needsCameraPermission()
        val askUnknownApps = needsUnknownAppsPermission()
        if (!askCamera && !askUnknownApps) {
            app.prefs.firstRunPermissionsPrompted = true
            return
        }

        val lang = app.prefs.lang
        val box = UiKit.vBox(this, 4)
        box.addView(
            UiKit.text(
                this,
                I18n.pick(
                    lang,
                    "Allow these permissions once so barcode scanning and automatic app updates work smoothly:",
                    "বারকোড স্ক্যান ও অটো-আপডেট সঠিকভাবে চালু রাখতে নিচের অনুমতিগুলো একবার দিন:"
                ),
                12.5f,
                UiColors.TEXT_SECONDARY,
                lang = lang
            )
        )
        box.addSpace(this, 10)

        fun addPermRow(title: String, desc: String, granted: Boolean) {
            val row = UiKit.hBox(this).apply {
                setCompatBackground(roundedBg(this@MainActivity, UiColors.MUTED_BG, UiColors.BORDER, 1, 12))
                setPadding(dp(12), dp(10), dp(12), dp(10))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(8) }
            }
            val txtCol = UiKit.vBox(this)
            txtCol.addView(UiKit.text(this, title, 13f, UiColors.NAVY, bold = true, lang = lang))
            txtCol.addView(UiKit.text(this, desc, 11f, UiColors.TEXT_MUTED, lang = lang))
            row.addView(txtCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(
                UiKit.badge(
                    this,
                    if (granted) I18n.pick(lang, "Ready", "চালু") else I18n.pick(lang, "Needed", "প্রয়োজন"),
                    if (granted) UiColors.EMERALD_SOFT else UiColors.GOLD_SOFT,
                    if (granted) UiColors.EMERALD else UiColors.GOLD_FG
                )
            )
            box.addView(row)
        }

        if (Build.VERSION.SDK_INT >= 23) {
            addPermRow(
                I18n.pick(lang, "Camera", "ক্যামেরা"),
                I18n.pick(lang, "Scan product barcodes & QR codes", "পণ্যের বারকোড ও QR স্ক্যান করার জন্য"),
                !askCamera
            )
        }
        if (Build.VERSION.SDK_INT >= 26) {
            addPermRow(
                I18n.pick(lang, "Install Unknown Apps", "আপডেট ইনস্টল অনুমতি"),
                I18n.pick(lang, "Install new GitHub app updates in-app", "অ্যাপের ভেতর থেকে নতুন আপডেট ইনস্টল করার জন্য"),
                !askUnknownApps
            )
        }

        UiKit.showThemedDialog(
            context = this,
            title = I18n.pick(lang, "Setup Permissions", "প্রয়োজনীয় অনুমতি"),
            bodyView = box,
            positiveLabel = I18n.pick(lang, "Allow All", "অনুমতি দিন"),
            negativeLabel = I18n.pick(lang, "Later", "পরে"),
            cancelable = false,
            lang = lang,
            onPositive = {
                app.prefs.firstRunPermissionsPrompted = true
                if (Build.VERSION.SDK_INT >= 23 && askCamera) {
                    chainUnknownAppsAfterPerm = askUnknownApps
                    requestPermissions(arrayOf(Manifest.permission.CAMERA), REQ_FIRST_RUN_PERMS)
                } else if (askUnknownApps) {
                    openUnknownAppSourcesSettings()
                }
            },
            onNegative = {
                app.prefs.firstRunPermissionsPrompted = true
            }
        )
    }

    private fun openUnknownAppSourcesSettings() {
        if (Build.VERSION.SDK_INT < 26) return
        try {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
        } catch (_: Exception) {
            UiKit.toast(
                this,
                I18n.pick(app.prefs.lang, "Open Settings → Install unknown apps to allow updates.", "সেটিংস থেকে Install unknown apps চালু করুন।")
            )
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_FIRST_RUN_PERMS && chainUnknownAppsAfterPerm) {
            chainUnknownAppsAfterPerm = false
            if (needsUnknownAppsPermission() && !isFinishing) {
                outerFrame.postDelayed({
                    if (!isFinishing) openUnknownAppSourcesSettings()
                }, 250L)
            }
        }
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (app.prefs.unlockedRole == "locked") {
            super.onBackPressed()
            return
        }
        if (activeTab != "overview") {
            activeTab = "overview"
            renderAll()
        } else {
            super.onBackPressed()
        }
    }
}
