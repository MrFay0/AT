package com.asfi.telecom.admin

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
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
import com.asfi.telecom.admin.ui.AppIconView
import com.asfi.telecom.admin.ui.BarcodeScannerActivity
import com.asfi.telecom.admin.ui.CashClosingScreen
import com.asfi.telecom.admin.ui.CatalogOrdersScreen
import com.asfi.telecom.admin.ui.CloudSyncDialog
import com.asfi.telecom.admin.ui.DuesScreen
import com.asfi.telecom.admin.ui.ExpensesScreen
import com.asfi.telecom.admin.ui.FlexiloadScreen
import com.asfi.telecom.admin.ui.InventoryScreen
import com.asfi.telecom.admin.ui.OffersDealsScreen
import com.asfi.telecom.admin.ui.OverviewScreen
import com.asfi.telecom.admin.ui.RestockBarcodesScreen
import com.asfi.telecom.admin.ui.SalesPosScreen
import com.asfi.telecom.admin.ui.StaffAccessScreen
import com.asfi.telecom.admin.ui.UiColors
import com.asfi.telecom.admin.ui.UiKit
import com.asfi.telecom.admin.ui.UpdateDialog
import com.asfi.telecom.admin.ui.dp
import com.asfi.telecom.admin.ui.gradientBg
import com.asfi.telecom.admin.ui.roundedBg
import com.asfi.telecom.admin.ui.setCompatBackground
import com.asfi.telecom.admin.util.I18n

class MainActivity : Activity() {
    companion object {
        private const val REQ_SCAN_QUICK = 9101
        private const val REQ_SCAN_POS = 9102
        private const val REQ_SCAN_RESTOCK = 9103
        private const val REQ_SCAN_INVENTORY = 9104
    }

    private lateinit var app: AsfiAdminApp
    private var activeTab = "overview" // overview, inventory, sales, dues, restock, expenses, flexiload, closing, catalog, offers, staff

    private lateinit var rootLayout: LinearLayout
    private lateinit var headerContainer: LinearLayout
    private lateinit var contentContainer: FrameLayout
    private lateinit var bottomNavContainer: LinearLayout

    private lateinit var overviewScreen: OverviewScreen
    private lateinit var inventoryScreen: InventoryScreen
    private lateinit var salesScreen: SalesPosScreen
    private lateinit var duesScreen: DuesScreen
    private lateinit var expensesScreen: ExpensesScreen
    private lateinit var flexiloadScreen: FlexiloadScreen
    private lateinit var closingScreen: CashClosingScreen
    private lateinit var catalogScreen: CatalogOrdersScreen
    private lateinit var restockScreen: RestockBarcodesScreen
    private lateinit var offersScreen: OffersDealsScreen
    private lateinit var staffScreen: StaffAccessScreen

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        app = application as AsfiAdminApp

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
            }
        )
        salesScreen = SalesPosScreen(this, app.db, app.prefs, refresh) {
            launchScanner(REQ_SCAN_POS, I18n.pick(app.prefs.lang, "Scan for POS", "POS এর জন্য স্ক্যান"))
        }
        duesScreen = DuesScreen(this, app.db, app.prefs, refresh)
        expensesScreen = ExpensesScreen(this, app.db, app.prefs, refresh)
        flexiloadScreen = FlexiloadScreen(this, app.db, app.prefs, refresh)
        closingScreen = CashClosingScreen(this, app.db, app.prefs, refresh)
        catalogScreen = CatalogOrdersScreen(this, app.db, app.prefs, refresh)
        restockScreen = RestockBarcodesScreen(this, app.db, app.prefs, refresh) {
            launchScanner(REQ_SCAN_RESTOCK, I18n.pick(app.prefs.lang, "Scan for Restock", "রিস্টকের জন্য স্ক্যান"))
        }
        offersScreen = OffersDealsScreen(this, app.db, app.prefs, refresh)
        staffScreen = StaffAccessScreen(this, app.db, app.prefs, refresh)

        rootLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(UiColors.CANVAS)
        }

        headerContainer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setCompatBackground(gradientBg(this@MainActivity, UiColors.NAVY_DEEP, UiColors.NAVY_SURFACE, 0))
        }
        contentContainer = FrameLayout(this)
        bottomNavContainer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(UiColors.WHITE)
        }

        rootLayout.addView(headerContainer, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        rootLayout.addView(View(this).apply {
            setBackgroundColor(UiColors.GOLD)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(2))
        })
        rootLayout.addView(contentContainer, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        rootLayout.addView(View(this).apply {
            setBackgroundColor(UiColors.BORDER)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1))
        })
        rootLayout.addView(bottomNavContainer, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        if (Build.VERSION.SDK_INT >= 20) {
            rootLayout.setOnApplyWindowInsetsListener { _, insets ->
                val top = getTopInset(insets)
                val bottom = getBottomInset(insets)
                headerContainer.setPadding(dp(12), top + dp(10), dp(10), dp(10))
                bottomNavContainer.setPadding(dp(6), dp(6), dp(6), bottom + dp(6))
                insets
            }
        } else {
            headerContainer.setPadding(dp(12), dp(10), dp(10), dp(10))
            bottomNavContainer.setPadding(dp(6), dp(6), dp(6), dp(6))
        }

        setContentView(rootLayout)
        renderAll()

        // Silently check GitHub Releases for a newer APK on launch (cooldown-throttled)
        UpdateDialog.checkSilentlyOnLaunch(this, app.prefs)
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

    private fun renderAll() {
        renderHeader()
        renderContent()
        renderBottomNav()
    }

    private fun renderHeader() {
        val lang = app.prefs.lang
        headerContainer.removeAllViews()

        val icon = ImageView(this).apply {
            setImageResource(R.mipmap.ic_launcher)
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(34)).apply { rightMargin = dp(10) }
        }
        headerContainer.addView(icon)

        val titleBox = UiKit.vBox(this)
        titleBox.addView(UiKit.text(this, I18n.pick(lang, "Asfi Telecom", "আসফি টেলিকম"), 15.5f, UiColors.WHITE, bold = true, lang = lang, maxLines = 1))
        val sub = if (app.prefs.isCloudSignedIn) {
            I18n.pick(lang, "Cloud Connected", "ক্লাউড সংযুক্ত")
        } else {
            val q = app.db.pendingSyncCount()
            if (q > 0) "Offline · $q queued" else I18n.pick(lang, "Offline Ready", "অফলাইন প্রস্তুত")
        }
        titleBox.addView(UiKit.text(this, sub, 10.5f, UiColors.GOLD, lang = lang, maxLines = 1))
        headerContainer.addView(titleBox, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        // Quick Barcode Scanner icon button
        val scanBtn = AppIconView(this, "barcode", UiColors.WHITE, UiColors.GOLD).apply {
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
        val syncBtn = AppIconView(this, "sync", if (app.prefs.isCloudSignedIn) Color.parseColor("#6EE7B7") else UiColors.GOLD).apply {
            setCompatBackground(roundedBg(this@MainActivity, UiColors.NAVY_SURFACE, 0, 0, 10))
            setPadding(dp(11), dp(11), dp(11), dp(11))
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(44)).apply { rightMargin = dp(6) }
            isClickable = true
            contentDescription = I18n.pick(lang, "Cloud Sync", "ক্লাউড সিঙ্ক")
            setOnClickListener {
                CloudSyncDialog.show(this@MainActivity, app.prefs, app.db, app.cloud) { renderAll() }
            }
        }
        headerContainer.addView(syncBtn)

        // Language Toggle pill
        val langBtn = TextView(this).apply {
            text = if (lang == "bn") "EN" else "বাং"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(UiColors.NAVY)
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

    private fun renderContent() {
        contentContainer.removeAllViews()
        val inner: View = when (activeTab) {
            "overview" -> overviewScreen.build()
            "inventory" -> inventoryScreen.build()
            "sales" -> salesScreen.build()
            "dues" -> duesScreen.build()
            "expenses" -> expensesScreen.build()
            "flexiload" -> flexiloadScreen.build()
            "closing" -> closingScreen.build()
            "catalog" -> catalogScreen.build()
            "restock" -> restockScreen.build()
            "offers" -> offersScreen.build()
            "staff" -> staffScreen.build()
            else -> overviewScreen.build()
        }
        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = true
            addView(inner)
        }
        contentContainer.addView(scroll, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    private fun renderBottomNav() {
        val lang = app.prefs.lang
        bottomNavContainer.removeAllViews()
        val moreIds = setOf("restock", "expenses", "flexiload", "closing", "catalog", "offers", "staff")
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
            val icon = AppIconView(this, iconKind, if (active) UiColors.NAVY else UiColors.TEXT_MUTED).apply {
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

    /** Clean 2-column visual tool launcher dialog instead of a plain text list. */
    private fun showMoreMenu(lang: String) {
        val entries = mutableListOf(
            Triple("restock", I18n.pick(lang, "Restock & Labels", "রিস্টক ও লেবেল"), "barcode"),
            Triple("expenses", I18n.pick(lang, "Expenses", "খরচের হিসাব"), "cash"),
            Triple("flexiload", I18n.pick(lang, "Flexiload", "ফ্লেক্সিলোড"), "phone"),
            Triple("closing", I18n.pick(lang, "Cash Closing", "ক্যাশ ক্লোজিং"), "chart"),
            Triple("catalog", I18n.pick(lang, "Orders & Repairs", "অর্ডার ও সার্ভিসিং"), "wrench"),
            Triple("offers", I18n.pick(lang, "Deals & Coupons", "অফার ও কুপন"), "tag")
        )
        if (app.prefs.isOwnerMode) {
            entries.add(Triple("staff", I18n.pick(lang, "Staff Access", "স্টাফ অ্যাক্সেস"), "users"))
        }
        entries.add(Triple("cloud", I18n.pick(lang, "Cloud Sync", "ক্লাউড সিঙ্ক"), "sync"))
        entries.add(Triple("update", I18n.pick(lang, "Updates (v${BuildConfig.VERSION_NAME})", "আপডেট (v${BuildConfig.VERSION_NAME})"), "chart"))

        val container = UiKit.vBox(this, 14)
        lateinit var dialog: AlertDialog
        var i = 0
        while (i < entries.size) {
            val row = UiKit.hBox(this)
            for (col in 0..1) {
                if (i + col < entries.size) {
                    val (id, label, iconKind) = entries[i + col]
                    val tile = UiKit.vBox(this, 12).apply {
                        gravity = Gravity.CENTER
                        setCompatBackground(
                            roundedBg(
                                this@MainActivity,
                                if (activeTab == id) UiColors.GOLD_SOFT else UiColors.MUTED_BG,
                                if (activeTab == id) UiColors.GOLD else UiColors.BORDER,
                                1, 14
                            )
                        )
                        minimumHeight = dp(76)
                        isClickable = true
                        setOnClickListener {
                            dialog.dismiss()
                            when (id) {
                                "cloud" -> CloudSyncDialog.show(this@MainActivity, app.prefs, app.db, app.cloud) { renderAll() }
                                "update" -> UpdateDialog.checkInteractive(this@MainActivity, app.prefs)
                                else -> {
                                    activeTab = id
                                    renderAll()
                                }
                            }
                        }
                        addView(AppIconView(this@MainActivity, iconKind, UiColors.NAVY, UiColors.RED).apply {
                            layoutParams = LinearLayout.LayoutParams(dp(24), dp(24))
                        })
                        addView(View(this@MainActivity), LinearLayout.LayoutParams(1, dp(6)))
                        addView(UiKit.text(this@MainActivity, label, 12f, UiColors.NAVY, bold = true, lang = lang).apply { gravity = Gravity.CENTER })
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

        dialog = AlertDialog.Builder(this)
            .setTitle(I18n.pick(lang, "More Tools", "আরও টুলস"))
            .setView(ScrollView(this).apply { addView(container) })
            .setNegativeButton(I18n.pick(lang, "Close", "বন্ধ"), null)
            .create()
        dialog.show()
    }

    private fun launchScanner(requestCode: Int, title: String) {
        val intent = Intent(this, BarcodeScannerActivity::class.java)
            .putExtra(BarcodeScannerActivity.EXTRA_TITLE, title)
        startActivityForResult(intent, requestCode)
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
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
                    AlertDialog.Builder(this)
                        .setTitle(I18n.pick(lang, "Scanned: $code", "স্ক্যান: $code"))
                        .setMessage(
                            I18n.pick(
                                lang,
                                "No product matches this barcode yet. Add it to Inventory or search in POS?",
                                "এই বারকোড দিয়ে কোনো পণ্য নেই। ইনভেন্টরিতে যোগ করবেন?"
                            )
                        )
                        .setPositiveButton(I18n.pick(lang, "Add to Stock", "স্টকে যোগ")) { _, _ ->
                            activeTab = "inventory"
                            inventoryScreen.handleScannedCode(code)
                        }
                        .setNegativeButton(I18n.pick(lang, "Search POS", "POS এ খুঁজুন")) { _, _ ->
                            activeTab = "sales"
                            renderAll()
                        }
                        .show()
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (activeTab != "overview") {
            activeTab = "overview"
            renderAll()
        } else {
            super.onBackPressed()
        }
    }
}
