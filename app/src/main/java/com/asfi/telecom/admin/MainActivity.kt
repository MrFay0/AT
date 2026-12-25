package com.asfi.telecom.admin

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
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
import com.asfi.telecom.admin.ui.BarcodeScannerActivity
import com.asfi.telecom.admin.ui.CashClosingScreen
import com.asfi.telecom.admin.ui.CatalogOrdersScreen
import com.asfi.telecom.admin.ui.CloudSyncDialog
import com.asfi.telecom.admin.ui.DuesScreen
import com.asfi.telecom.admin.ui.ExpensesScreen
import com.asfi.telecom.admin.ui.FlexiloadScreen
import com.asfi.telecom.admin.ui.OffersDealsScreen
import com.asfi.telecom.admin.ui.OverviewScreen
import com.asfi.telecom.admin.ui.RestockBarcodesScreen
import com.asfi.telecom.admin.ui.SalesPosScreen
import com.asfi.telecom.admin.ui.StaffAccessScreen
import com.asfi.telecom.admin.ui.UiColors
import com.asfi.telecom.admin.ui.UiKit
import com.asfi.telecom.admin.ui.dp
import com.asfi.telecom.admin.ui.roundedBg
import com.asfi.telecom.admin.ui.setCompatBackground
import com.asfi.telecom.admin.util.I18n

class MainActivity : Activity() {
    companion object {
        private const val REQ_SCAN_QUICK = 9101
        private const val REQ_SCAN_POS = 9102
        private const val REQ_SCAN_RESTOCK = 9103
    }

    private lateinit var app: AsfiAdminApp
    private var activeTab = "overview" // overview, sales, dues, restock, expenses, flexiload, closing, catalog, offers, staff

    private lateinit var rootLayout: LinearLayout
    private lateinit var headerContainer: LinearLayout
    private lateinit var contentContainer: FrameLayout
    private lateinit var bottomNavContainer: LinearLayout

    private lateinit var overviewScreen: OverviewScreen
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

        // Seed offline starter catalog once so shop manager works immediately on Android 4.1.2
        if (!app.prefs.seededLocal) {
            app.db.seedStarterIfEmpty(queueSync = false)
            app.prefs.seededLocal = true
        }

        val navigate: (String) -> Unit = { tab ->
            activeTab = tab
            renderAll()
        }
        val refresh: () -> Unit = { renderAll() }

        overviewScreen = OverviewScreen(this, app.db, app.prefs, navigate, refresh)
        salesScreen = SalesPosScreen(this, app.db, app.prefs, refresh) { launchScanner(REQ_SCAN_POS, I18n.pick(app.prefs.lang, "Scan for POS", "POS এর জন্য স্ক্যান")) }
        duesScreen = DuesScreen(this, app.db, app.prefs, refresh)
        expensesScreen = ExpensesScreen(this, app.db, app.prefs, refresh)
        flexiloadScreen = FlexiloadScreen(this, app.db, app.prefs, refresh)
        closingScreen = CashClosingScreen(this, app.db, app.prefs, refresh)
        catalogScreen = CatalogOrdersScreen(this, app.db, app.prefs, refresh)
        restockScreen = RestockBarcodesScreen(this, app.db, app.prefs, refresh) { launchScanner(REQ_SCAN_RESTOCK, I18n.pick(app.prefs.lang, "Scan for Restock", "রিস্টকের জন্য স্ক্যান")) }
        offersScreen = OffersDealsScreen(this, app.db, app.prefs, refresh)
        staffScreen = StaffAccessScreen(this, app.db, app.prefs, refresh)

        rootLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(UiColors.CANVAS)
        }

        headerContainer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(UiColors.NAVY)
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

        // Handle modern Android 15/16 edge-to-edge system bars without breaking Android 4.1.2 (API 16)
        if (Build.VERSION.SDK_INT >= 20) {
            rootLayout.setOnApplyWindowInsetsListener { _, insets ->
                val top = getTopInset(insets)
                val bottom = getBottomInset(insets)
                headerContainer.setPadding(dp(12), top + dp(8), dp(10), dp(8))
                bottomNavContainer.setPadding(dp(4), dp(4), dp(4), bottom + dp(4))
                insets
            }
        } else {
            headerContainer.setPadding(dp(12), dp(8), dp(10), dp(8))
            bottomNavContainer.setPadding(dp(4), dp(4), dp(4), dp(4))
        }

        setContentView(rootLayout)
        renderAll()
    }

    @Suppress("DEPRECATION")
    private fun getTopInset(insets: WindowInsets): Int {
        return if (Build.VERSION.SDK_INT >= 30) {
            insets.getInsets(WindowInsets.Type.statusBars() or WindowInsets.Type.displayCutout()).top
        } else {
            insets.systemWindowInsetTop
        }
    }

    @Suppress("DEPRECATION")
    private fun getBottomInset(insets: WindowInsets): Int {
        return if (Build.VERSION.SDK_INT >= 30) {
            insets.getInsets(WindowInsets.Type.navigationBars()).bottom
        } else {
            insets.systemWindowInsetBottom
        }
    }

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
        titleBox.addView(UiKit.text(this, I18n.pick(lang, "Asfi Telecom", "আসফি টেলিকম"), 15f, UiColors.WHITE, bold = true, lang = lang))
        val sub = if (app.prefs.isCloudSignedIn) {
            I18n.pick(lang, "Cloud Synced · Admin", "ক্লাউড সংযুক্ত")
        } else {
            val q = app.db.pendingSyncCount()
            if (q > 0) "Local Mode · $q queued" else I18n.pick(lang, "Admin · Offline Ready", "অ্যাডমিন · অফলাইন")
        }
        titleBox.addView(UiKit.text(this, sub, 10f, UiColors.GOLD, mono = false, lang = lang))
        headerContainer.addView(titleBox, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        // Quick Barcode Scanner button (always 1 tap away, crisp Canvas bars icon for API 16+)
        val scanBtn = BarcodeIconView(this).apply {
            setCompatBackground(roundedBg(this@MainActivity, UiColors.NAVY_SURFACE, UiColors.GOLD, 1, 8))
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(44)).apply { rightMargin = dp(6) }
            isClickable = true
            contentDescription = I18n.pick(lang, "Scan Barcode", "বারকোড স্ক্যান")
            setOnClickListener {
                launchScanner(REQ_SCAN_QUICK, I18n.pick(lang, "Scan Barcode", "বারকোড স্ক্যান"))
            }
        }
        headerContainer.addView(scanBtn)

        // Sync button (44dp+ touch target)
        val syncBtn = TextView(this).apply {
            text = if (app.prefs.isCloudSignedIn) "☁" else "⟳"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setTextColor(UiColors.GOLD)
            setCompatBackground(roundedBg(this@MainActivity, UiColors.NAVY_SURFACE, 0, 0, 8))
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(44)).apply { rightMargin = dp(6) }
            isClickable = true
            setOnClickListener {
                CloudSyncDialog.show(this@MainActivity, app.prefs, app.db, app.cloud) { renderAll() }
            }
        }
        headerContainer.addView(syncBtn)

        // Language toggle (48dp min height)
        val langBtn = TextView(this).apply {
            text = if (lang == "bn") "EN" else "বাং"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(UiColors.NAVY)
            typeface = AppFonts.display
            paint.isFakeBoldText = true
            setCompatBackground(roundedBg(this@MainActivity, UiColors.GOLD, 0, 0, 8))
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
        val moreIds = setOf("expenses", "flexiload", "closing", "catalog", "offers", "staff")
        val items = listOf(
            Triple("sales", I18n.pick(lang, "POS", "POS"), "▤"),
            Triple("overview", I18n.pick(lang, "Home", "হোম"), "◉"),
            Triple("restock", I18n.pick(lang, "Restock", "রিস্টক"), "▦"),
            Triple("dues", I18n.pick(lang, "Dues", "বাকি"), "৳"),
            Triple("more", I18n.pick(lang, "More", "আরও"), "☰")
        )
        for ((id, lbl, glyph) in items) {
            val active = if (id == "more") activeTab in moreIds else activeTab == id
            val tabBox = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                minimumHeight = dp(52)
                setPadding(dp(4), dp(6), dp(4), dp(6))
                if (active) {
                    setCompatBackground(roundedBg(this@MainActivity, UiColors.GOLD_SOFT, 0, 0, 10))
                } else {
                    setBackgroundColor(Color.TRANSPARENT)
                }
                isClickable = true
                setOnClickListener {
                    if (id == "more") showMoreMenu(lang)
                    else { activeTab = id; renderAll() }
                }
            }
            tabBox.addView(UiKit.text(this, glyph, 15f, if (active) UiColors.NAVY else UiColors.TEXT_MUTED, bold = true).apply { gravity = Gravity.CENTER })
            tabBox.addView(UiKit.text(this, lbl, 10f, if (active) UiColors.NAVY else UiColors.TEXT_MUTED, bold = active, lang = lang).apply { gravity = Gravity.CENTER })
            bottomNavContainer.addView(tabBox, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
    }

    private fun showMoreMenu(lang: String) {
        val options = mutableListOf(
            "expenses" to I18n.pick(lang, "Expenses (খরচের হিসাব)", "খরচের হিসাব"),
            "flexiload" to I18n.pick(lang, "Flexiload & Offers", "ফ্লেক্সিলোড ও অফার"),
            "closing" to I18n.pick(lang, "Daily Cash Closing", "দৈনিক ক্যাশ ক্লোজিং"),
            "catalog" to I18n.pick(lang, "Catalog, Orders & Repairs", "পণ্য, অর্ডার ও সার্ভিসিং"),
            "offers" to I18n.pick(lang, "Deals, Banners & Coupons", "অফার, ডিল ও কুপন")
        )
        if (app.prefs.isOwnerMode) {
            options.add("staff" to I18n.pick(lang, "Staff Access", "স্টাফ ও অ্যাক্সেস"))
        }
        options.add("cloud" to I18n.pick(lang, "Cloud Sync & Account", "ক্লাউড সিঙ্ক ও অ্যাকাউন্ট"))
        val labels = options.map { it.second }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle(I18n.pick(lang, "Shop Manager Tools", "শপ ম্যানেজার টুলস"))
            .setItems(labels) { _, which ->
                val chosen = options[which].first
                if (chosen == "cloud") {
                    CloudSyncDialog.show(this, app.prefs, app.db, app.cloud) { renderAll() }
                } else {
                    activeTab = chosen
                    renderAll()
                }
            }
            .show()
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
                        .setTitle(I18n.pick(lang, "Barcode: $code", "বারকোড: $code"))
                        .setMessage(
                            I18n.pick(
                                lang,
                                "No product matches this SKU yet. Add it in Restock or search in POS?",
                                "এই SKU দিয়ে কোনো পণ্য নেই। রিস্টকে নতুন পণ্য যোগ করবেন?"
                            )
                        )
                        .setPositiveButton(I18n.pick(lang, "Restock / Add", "রিস্টক / যোগ")) { _, _ ->
                            activeTab = "restock"
                            restockScreen.handleScannedCode(code)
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

    /** Tiny vector-sharp barcode icon rendered via Canvas so it never renders tofu on Android 4.1.2. */
    private class BarcodeIconView(context: Context) : View(context) {
        private val barPaint = Paint().apply { color = UiColors.WHITE; style = Paint.Style.FILL }
        private val linePaint = Paint().apply {
            color = UiColors.GOLD
            style = Paint.Style.STROKE
            strokeWidth = context.dp(2).toFloat()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            val top = h * 0.25f
            val bot = h * 0.75f
            val startX = w * 0.22f
            val usable = w * 0.56f
            val xs = floatArrayOf(0f, 0.14f, 0.24f, 0.42f, 0.56f, 0.68f, 0.84f, 0.94f)
            val ws = floatArrayOf(0.08f, 0.05f, 0.10f, 0.06f, 0.05f, 0.10f, 0.05f, 0.06f)
            for (i in xs.indices) {
                val l = startX + usable * xs[i]
                canvas.drawRect(l, top, l + usable * ws[i], bot, barPaint)
            }
            val midY = h * 0.5f
            canvas.drawLine(w * 0.16f, midY, w * 0.84f, midY, linePaint)
        }
    }
}
