package com.asfi.telecom.admin.ui

import android.app.AlertDialog
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.asfi.telecom.admin.data.AsfiDbHelper
import com.asfi.telecom.admin.data.SessionPrefs
import com.asfi.telecom.admin.data.StarterCatalog
import com.asfi.telecom.admin.model.FormatUtil
import com.asfi.telecom.admin.model.Product
import com.asfi.telecom.admin.model.ProductCost
import com.asfi.telecom.admin.model.RestockBatch
import com.asfi.telecom.admin.model.RestockBatchItem
import com.asfi.telecom.admin.util.BarcodeCipher
import com.asfi.telecom.admin.util.I18n
import com.asfi.telecom.admin.util.ProductImageLoader
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors

/**
 * Dedicated modern Storage / Stock / Inventory Management System.
 * Simple to read at a glance, with category filtering, sorting, stock health bars,
 * synced product photos, details/descriptions, quick +/- adjustment, barcode sticker popup,
 * A4 PDF handoff, CSV export, and camera scan support.
 */
class InventoryScreen(
    private val context: Context,
    private val db: AsfiDbHelper,
    private val prefs: SessionPrefs,
    private val onDataChanged: () -> Unit,
    private val onOpenScanner: () -> Unit = {},
    private val onSellProduct: (Product) -> Unit = {},
    private val onPickImage: (((Uri?) -> Unit) -> Unit)? = null,
    private val onPrintA4ForProduct: ((Product) -> Unit)? = null
) {
    private var selectedCategory = "all"
    private var stockFilter = "all" // all | in | low | out
    private var sortBy = "name_asc" // name_asc | stock_asc | stock_desc | price_asc | price_desc | value_desc
    private var searchQuery = ""
    private var pendingDialogSku: String? = null
    private var openNewProductAfterScan = false

    fun handleScannedCode(rawCode: String) {
        val code = rawCode.trim().uppercase()
        if (code.isEmpty()) return
        val existing = db.getProducts().firstOrNull {
            BarcodeCipher.getEffectiveProductSku(it).equals(code, ignoreCase = true)
        }
        if (existing != null) {
            searchQuery = code
            selectedCategory = "all"
            stockFilter = "all"
            onDataChanged()
            showQuickAdjustDialog(existing, prefs.lang)
        } else {
            pendingDialogSku = code
            openNewProductAfterScan = true
            onDataChanged()
        }
    }

    fun build(): View {
        val lang = prefs.lang
        val root = UiKit.vBox(context, 14)

        val allProducts = db.getProducts()
        val costsMap = db.getProductCostsMap()

        // Open Add Product dialog automatically if user scanned an unknown barcode for inventory
        if (openNewProductAfterScan) {
            val scanned = pendingDialogSku
            openNewProductAfterScan = false
            pendingDialogSku = null
            root.post { showProductDialog(null, lang, scanned) }
        }

        val totalItems = allProducts.size
        val totalUnits = allProducts.sumOf { it.stock }
        val retailValue = allProducts.sumOf { it.price * it.stock }
        val costValue = allProducts.sumOf { (costsMap[it.id] ?: 0.0) * it.stock }
        val lowCount = allProducts.count { it.stock in 1..5 }
        val outCount = allProducts.count { it.stock <= 0 }

        // Page Header
        val header = UiKit.hBox(context)
        val titleCol = UiKit.vBox(context)
        titleCol.addView(UiKit.text(context, I18n.pick(lang, "Inventory & Stock", "স্টক ও ইনভেন্টরি"), 20f, UiColors.NAVY, bold = true, lang = lang))
        titleCol.addView(UiKit.text(context, I18n.pick(lang, "Manage storage, categories & pricing", "পণ্য, ক্যাটাগরি ও স্টক পরিচালনা"), 11.5f, UiColors.TEXT_MUTED, lang = lang))
        header.addView(titleCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(UiKit.outlineBtn(context, I18n.pick(lang, "CSV", "CSV"), minHeightDp = 44) {
            exportInventoryCsv(allProducts, costsMap)
        })
        header.addHSpace(context, 6)
        header.addView(UiKit.goldBtn(context, I18n.pick(lang, "+ Add", "+ নতুন"), minHeightDp = 44) {
            showProductDialog(null, lang)
        })
        root.addView(header)
        root.addSpace(context, 12)

        // Hero Summary Card
        val hero = UiKit.heroCard(context, 15, 12)
        val metricsRow = UiKit.hBox(context)
        metricsRow.addView(heroStat(I18n.pick(lang, "Products", "আইটেম"), totalItems.toString(), Color.WHITE), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        metricsRow.addView(heroDivider(), LinearLayout.LayoutParams(context.dp(1), context.dp(34)))
        metricsRow.addView(heroStat(I18n.pick(lang, "Total Units", "মোট পিস"), totalUnits.toString(), UiColors.GOLD), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        metricsRow.addView(heroDivider(), LinearLayout.LayoutParams(context.dp(1), context.dp(34)))
        metricsRow.addView(heroStat(I18n.pick(lang, "Stock Value", "মোট মূল্য"), FormatUtil.formatCompact(retailValue), Color.parseColor("#6EE7B7")), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        hero.addView(metricsRow)

        if (prefs.isOwnerMode && !prefs.hideProfit) {
            hero.addSpace(context, 10)
            val estProfit = (retailValue - costValue).coerceAtLeast(0.0)
            val ownerRow = UiKit.hBox(context)
            ownerRow.addView(
                UiKit.text(
                    context,
                    "${I18n.pick(lang, "Wholesale Cost", "ক্রয়মূল্য")}: ${FormatUtil.formatCompact(costValue)}  ·  ${I18n.pick(lang, "Est. Profit", "সম্ভাব্য লাভ")}: ${FormatUtil.formatCompact(estProfit)}",
                    11f, Color.parseColor("#CBD5E1"), mono = true, maxLines = 1
                )
            )
            hero.addView(ownerRow)
        }

        // Clickable Quick Alert Pills inside Hero Card
        hero.addSpace(context, 10)
        val pills = UiKit.hBox(context)
        pills.addView(
            heroFilterPill(
                I18n.pick(lang, "Low Stock: $lowCount", "কম স্টক: $lowCount"),
                stockFilter == "low",
                UiColors.AMBER
            ) { stockFilter = if (stockFilter == "low") "all" else "low"; onDataChanged() },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = context.dp(8) }
        )
        pills.addView(
            heroFilterPill(
                I18n.pick(lang, "Out of Stock: $outCount", "স্টক শেষ: $outCount"),
                stockFilter == "out",
                UiColors.RED
            ) { stockFilter = if (stockFilter == "out") "all" else "out"; onDataChanged() },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        hero.addView(pills)
        root.addView(hero)

        // Search + Scan + Sort Bar
        val searchBox = UiKit.card(context, 10, UiColors.WHITE, UiColors.BORDER, 14, 10)
        val sRow = UiKit.hBox(context)
        val searchEt = UiKit.input(context, I18n.pick(lang, "Search name, brand, SKU or cipher...", "নাম, ব্র্যান্ড, SKU খুঁজুন..."), searchQuery).apply {
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setCompatBackground(roundedBg(context, UiColors.MUTED_BG, 0, 0, 10))
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                    searchQuery = text.toString().trim()
                    onDataChanged()
                    true
                } else false
            }
        }
        sRow.addView(searchEt, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = context.dp(6) })

        val scanBtn = AppIconView(context, "barcode", UiColors.NAVY, UiColors.RED).apply {
            setCompatBackground(roundedBg(context, UiColors.GOLD, 0, 0, 10))
            setPadding(context.dp(10), context.dp(10), context.dp(10), context.dp(10))
            layoutParams = LinearLayout.LayoutParams(context.dp(48), context.dp(48)).apply { rightMargin = context.dp(6) }
            isClickable = true
            contentDescription = I18n.pick(lang, "Scan Barcode", "বারকোড স্ক্যান")
            setOnClickListener { onOpenScanner() }
        }
        sRow.addView(scanBtn)

        sRow.addView(UiKit.navyBtn(context, I18n.pick(lang, "Go", "খুঁজুন"), minHeightDp = 48) {
            searchQuery = searchEt.text.toString().trim()
            onDataChanged()
        })
        searchBox.addView(sRow)

        if (searchQuery.isNotEmpty()) {
            searchBox.addSpace(context, 6)
            val activeSearchRow = UiKit.hBox(context)
            activeSearchRow.addView(
                UiKit.badge(context, I18n.pick(lang, "Filter: \"$searchQuery\"", "খোঁজা: \"$searchQuery\""), UiColors.BLUE_SOFT, UiColors.BLUE),
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { rightMargin = context.dp(8) }
            )
            activeSearchRow.addView(
                UiKit.text(context, I18n.pick(lang, "Clear", "মুছুন"), 12f, UiColors.RED, bold = true).apply {
                    setPadding(context.dp(8), context.dp(6), context.dp(8), context.dp(6))
                    isClickable = true
                    setOnClickListener { searchQuery = ""; onDataChanged() }
                }
            )
            searchBox.addView(activeSearchRow)
        }
        root.addView(searchBox)

        // Category Filter Chips (with live item counts)
        val catScroll = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false }
        val catRow = UiKit.hBox(context)
        val catCounts = allProducts.groupingBy { it.category }.eachCount()
        val categories = listOf("all" to I18n.pick(lang, "All ($totalItems)", "সব ($totalItems)")) +
            I18n.PRODUCT_CATEGORIES.map { key ->
                val c = catCounts[key] ?: 0
                key to "${I18n.categoryLabel(key, lang)} ($c)"
            }
        categories.forEachIndexed { idx, (key, label) ->
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                if (idx > 0) leftMargin = context.dp(6)
            }
            catRow.addView(UiKit.chip(context, label, selectedCategory == key) {
                selectedCategory = key
                onDataChanged()
            }, lp)
        }
        catScroll.addView(catRow)
        root.addView(catScroll)
        root.addSpace(context, 8)

        // Stock Health Filter + Sort Controls Row
        val ctrlRow = UiKit.hBox(context)
        val statusScroll = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false }
        val stRow = UiKit.hBox(context)
        listOf(
            "all" to I18n.pick(lang, "All", "সব"),
            "in" to I18n.pick(lang, "Healthy", "পর্যাপ্ত"),
            "low" to I18n.pick(lang, "Low ≤5", "কম ≤5"),
            "out" to I18n.pick(lang, "Out", "শেষ")
        ).forEachIndexed { idx, (key, lbl) ->
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                if (idx > 0) leftMargin = context.dp(5)
            }
            stRow.addView(UiKit.safeButton(
                context, lbl,
                if (stockFilter == key) UiColors.GOLD_SOFT else UiColors.WHITE,
                if (stockFilter == key) UiColors.NAVY else UiColors.TEXT_SECONDARY,
                if (stockFilter == key) UiColors.GOLD else UiColors.BORDER,
                minHeightDp = 40, sizeSp = 11.5f, radiusDp = 16
            ) { stockFilter = key; onDataChanged() }, lp)
        }
        statusScroll.addView(stRow)
        ctrlRow.addView(statusScroll, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = context.dp(8) })

        val sortBtn = UiKit.hBox(context).apply {
            setCompatBackground(roundedBg(context, UiColors.WHITE, UiColors.BORDER_STRONG, 1, 12))
            setPadding(context.dp(10), context.dp(8), context.dp(10), context.dp(8))
            minimumHeight = context.dp(42)
            isClickable = true
            setOnClickListener { showSortDialog(lang) }
            addView(AppIconView(context, "sort", UiColors.NAVY).apply {
                layoutParams = LinearLayout.LayoutParams(context.dp(16), context.dp(16)).apply { rightMargin = context.dp(5) }
            })
            addView(UiKit.text(context, sortLabel(sortBy, lang), 11.5f, UiColors.NAVY, bold = true, lang = lang))
        }
        ctrlRow.addView(sortBtn)
        root.addView(ctrlRow)
        root.addSpace(context, 10)

        // Filter & Sort Products
        val q = searchQuery.trim().lowercase()
        val filtered = allProducts
            .filter { selectedCategory == "all" || it.category == selectedCategory }
            .filter {
                when (stockFilter) {
                    "in" -> it.stock > 5
                    "low" -> it.stock in 1..5
                    "out" -> it.stock <= 0
                    else -> true
                }
            }
            .filter {
                q.isEmpty() ||
                    it.nameEn.lowercase().contains(q) ||
                    it.nameBn.lowercase().contains(q) ||
                    it.brand.lowercase().contains(q) ||
                    BarcodeCipher.getEffectiveProductSku(it).lowercase().contains(q) ||
                    BarcodeCipher.getEffectivePriceCode(it).lowercase().contains(q)
            }
            .let { list ->
                when (sortBy) {
                    "stock_asc" -> list.sortedBy { it.stock }
                    "stock_desc" -> list.sortedByDescending { it.stock }
                    "price_asc" -> list.sortedBy { it.price }
                    "price_desc" -> list.sortedByDescending { it.price }
                    "value_desc" -> list.sortedByDescending { it.price * it.stock }
                    else -> list.sortedBy { it.nameEn.lowercase() }
                }
            }

        // Result count bar
        val countRow = UiKit.hBox(context)
        countRow.addView(
            UiKit.text(
                context,
                I18n.pick(lang, "Showing ${filtered.size} of $totalItems products", "$totalItems টির মধ্যে ${filtered.size}টি পণ্য"),
                12f, UiColors.TEXT_MUTED, bold = true, lang = lang
            ),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        if (selectedCategory != "all" || stockFilter != "all" || searchQuery.isNotEmpty()) {
            countRow.addView(UiKit.text(context, I18n.pick(lang, "Reset", "রিসেট"), 12f, UiColors.BLUE, bold = true).apply {
                setPadding(context.dp(8), context.dp(4), context.dp(4), context.dp(4))
                isClickable = true
                setOnClickListener {
                    selectedCategory = "all"; stockFilter = "all"; searchQuery = ""
                    onDataChanged()
                }
            })
        }
        root.addView(countRow)
        root.addSpace(context, 8)

        if (filtered.isEmpty()) {
            root.addView(
                UiKit.emptyState(
                    context,
                    I18n.pick(lang, "No products match your filter.\nTap + Add or scan a barcode.", "কোনো পণ্য পাওয়া যায়নি।\n+ নতুন বা স্ক্যান চাপুন।"),
                    lang,
                    "box"
                )
            )
            return root
        }

        // Inventory Product Cards
        for (p in filtered) {
            root.addView(buildProductCard(p, costsMap[p.id] ?: 0.0, lang))
        }
        return root
    }

    private fun buildProductCard(p: Product, unitCost: Double, lang: String): LinearLayout {
        val sku = BarcodeCipher.getEffectiveProductSku(p)
        val cipher = BarcodeCipher.getEffectivePriceCode(p)
        val card = UiKit.card(context, 12, UiColors.WHITE, if (p.stock <= 0) UiColors.RED_SOFT else UiColors.BORDER, 16, 10)

        // Top info row (tap to open full Product Details popup)
        val top = UiKit.hBox(context, Gravity.TOP).apply {
            isClickable = true
            setOnClickListener { showProductDetailsDialog(p, unitCost, lang) }
        }
        val thumb = ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setCompatBackground(roundedBg(context, UiColors.MUTED_BG, UiColors.BORDER, 1, 10))
            layoutParams = LinearLayout.LayoutParams(context.dp(58), context.dp(58)).apply { rightMargin = context.dp(10) }
            contentDescription = p.nameEn
        }
        ProductImageLoader.loadInto(thumb, p.imageUrl, 160)
        top.addView(thumb)

        val info = UiKit.vBox(context)
        info.addView(
            UiKit.text(context, if (lang == "bn") p.nameBn.ifEmpty { p.nameEn } else p.nameEn, 13.5f, UiColors.TEXT_PRIMARY, bold = true, lang = lang, maxLines = 2)
        )
        info.addSpace(context, 3)

        val meta = UiKit.hBox(context)
        meta.addView(
            UiKit.badge(context, I18n.categoryLabel(p.category, lang), UiColors.NAVY_SOFT, UiColors.NAVY),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { rightMargin = context.dp(5) }
        )
        if (p.brand.isNotEmpty()) {
            meta.addView(UiKit.text(context, p.brand, 11f, UiColors.TEXT_MUTED, maxLines = 1))
        }
        info.addView(meta)
        val activeDesc = (if (lang == "bn") p.descriptionBn.ifEmpty { p.descriptionEn } else p.descriptionEn.ifEmpty { p.descriptionBn }).trim()
        if (activeDesc.isNotEmpty()) {
            info.addSpace(context, 2)
            info.addView(UiKit.text(context, activeDesc, 10.5f, UiColors.TEXT_SECONDARY, lang = lang, maxLines = 1))
        }
        info.addSpace(context, 3)
        info.addView(UiKit.text(context, "$sku · [$cipher]", 10.5f, UiColors.TEXT_MUTED, mono = true))
        top.addView(info, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = context.dp(6) })

        val priceCol = UiKit.vBox(context).apply { gravity = Gravity.END }
        priceCol.addView(UiKit.text(context, FormatUtil.formatBDT(p.price), 15f, UiColors.NAVY, bold = true, mono = true))
        if (p.compareAtPrice > p.price && p.compareAtPrice > 0) {
            priceCol.addView(
                UiKit.text(context, "MRP ${FormatUtil.formatBDT(p.compareAtPrice)}", 10f, UiColors.TEXT_MUTED, mono = true).apply {
                    paintFlags = paintFlags or android.graphics.Paint.STRIKE_THRU_TEXT_FLAG
                }
            )
        }
        if (prefs.isOwnerMode && !prefs.hideProfit && unitCost > 0) {
            val margin = p.price - unitCost
            priceCol.addSpace(context, 2)
            priceCol.addView(
                UiKit.badge(
                    context,
                    "${if (margin >= 0) "+" else ""}${FormatUtil.formatBDT(margin)}",
                    if (margin >= 0) UiColors.EMERALD_BG else UiColors.RED_BG,
                    if (margin >= 0) UiColors.EMERALD else UiColors.RED,
                    mono = true
                )
            )
        }
        top.addView(priceCol)
        card.addView(top)

        // Stock health progress bar row
        card.addSpace(context, 8)
        val (statusText, statusColor) = when {
            p.stock <= 0 -> I18n.pick(lang, "Out of stock", "স্টক শেষ") to UiColors.RED
            p.stock <= 5 -> I18n.pick(lang, "Low: ${p.stock} left", "কম: ${p.stock} পিস") to UiColors.ORANGE
            p.stock <= 10 -> I18n.pick(lang, "${p.stock} in stock", "${p.stock} পিস") to UiColors.AMBER
            else -> I18n.pick(lang, "${p.stock} in stock", "${p.stock} পিস") to UiColors.EMERALD
        }
        val barLabelRow = UiKit.hBox(context)
        barLabelRow.addView(UiKit.text(context, statusText, 11f, statusColor, bold = true, lang = lang), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        barLabelRow.addView(UiKit.text(context, I18n.pick(lang, "Value: ${FormatUtil.formatBDT(p.price * p.stock)}", "মূল্য: ${FormatUtil.formatBDT(p.price * p.stock)}"), 10.5f, UiColors.TEXT_MUTED, mono = true))
        card.addView(barLabelRow)
        card.addSpace(context, 4)
        card.addView(UiKit.stockProgressBar(context, p.stock, 30))

        // Action strip: Stepper [- qty +] | Sell | Label | Edit
        card.addSpace(context, 10)
        val actions = UiKit.hBox(context)

        // Quick stock stepper group
        val stepper = UiKit.hBox(context).apply {
            setCompatBackground(roundedBg(context, UiColors.MUTED_BG, UiColors.BORDER, 1, 10))
        }
        stepper.addView(UiKit.safeButton(context, "−", Color.TRANSPARENT, UiColors.NAVY, 0, minHeightDp = 44, sizeSp = 16f, radiusDp = 10) {
            if (p.stock > 0) {
                db.saveProduct(p.copy(stock = p.stock - 1, updatedAtIso = FormatUtil.nowIsoTimestamp()))
                onDataChanged()
            }
        })
        stepper.addView(UiKit.text(context, p.stock.toString(), 13f, UiColors.NAVY, bold = true, mono = true).apply {
            gravity = Gravity.CENTER
            minWidth = context.dp(34)
            minHeight = context.dp(44)
            isClickable = true
            setOnClickListener { showQuickAdjustDialog(p, lang) }
        })
        stepper.addView(UiKit.safeButton(context, "+", Color.TRANSPARENT, UiColors.NAVY, 0, minHeightDp = 44, sizeSp = 16f, radiusDp = 10) {
            db.saveProduct(p.copy(stock = p.stock + 1, updatedAtIso = FormatUtil.nowIsoTimestamp()))
            onDataChanged()
        })
        actions.addView(stepper, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { rightMargin = context.dp(6) })

        actions.addView(
            UiKit.softBtn(context, I18n.pick(lang, "Sell", "বিক্রয়"), UiColors.GOLD_SOFT, UiColors.NAVY, minHeightDp = 44) {
                onSellProduct(p)
            },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = context.dp(6) }
        )
        actions.addView(
            UiKit.softBtn(context, I18n.pick(lang, "Label", "লেবেল"), UiColors.NAVY_SOFT, UiColors.NAVY, minHeightDp = 44) {
                showBarcodeStickerDialog(p, lang)
            },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = context.dp(6) }
        )
        actions.addView(
            UiKit.outlineBtn(context, I18n.pick(lang, "Edit", "এডিট"), minHeightDp = 44) {
                showProductDialog(p, lang)
            },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        card.addView(actions)
        return card
    }

    private fun showQuickAdjustDialog(p: Product, lang: String) {
        val box = UiKit.vBox(context, 16)
        box.addView(UiKit.text(context, if (lang == "bn") p.nameBn else p.nameEn, 14f, UiColors.NAVY, bold = true, lang = lang))
        box.addView(UiKit.text(context, "${BarcodeCipher.getEffectiveProductSku(p)} · ${I18n.pick(lang, "Current stock", "বর্তমান স্টক")}: ${p.stock}", 12f, UiColors.TEXT_MUTED, mono = true))
        box.addSpace(context, 10)

        val qtyEt = UiKit.input(context, p.stock.toString(), p.stock.toString(), InputType.TYPE_CLASS_NUMBER, mono = true)
        box.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Set Exact Stock Quantity", "নতুন মোট স্টক সংখ্যা"), lang))
        box.addView(qtyEt)
        box.addSpace(context, 10)

        // One-tap delta pills
        val dRow1 = UiKit.hBox(context)
        listOf(-5, -1, 1, 5, 10, 25).forEachIndexed { idx, delta ->
            val lbl = if (delta > 0) "+$delta" else "$delta"
            val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (idx > 0) leftMargin = context.dp(4)
            }
            dRow1.addView(
                UiKit.safeButton(
                    context, lbl,
                    if (delta > 0) UiColors.EMERALD_BG else UiColors.RED_BG,
                    if (delta > 0) UiColors.EMERALD else UiColors.RED,
                    0, minHeightDp = 42, sizeSp = 12f, radiusDp = 10
                ) {
                    val cur = FormatUtil.parseInt(qtyEt.text.toString())
                    qtyEt.setText((cur + delta).coerceAtLeast(0).toString())
                },
                lp
            )
        }
        box.addView(dRow1)

        var dlgRef: android.app.Dialog? = null
        dlgRef = UiKit.showThemedDialog(
            context = context,
            title = I18n.pick(lang, "Adjust Stock", "স্টক সমন্বয়"),
            bodyView = box,
            positiveLabel = I18n.pick(lang, "Update", "আপডেট"),
            negativeLabel = I18n.pick(lang, "Cancel", "বাতিল"),
            lang = lang,
            onPositive = {
                val next = FormatUtil.parseInt(qtyEt.text.toString()).coerceAtLeast(0)
                val diff = next - p.stock
                db.saveProduct(p.copy(stock = next, updatedAtIso = FormatUtil.nowIsoTimestamp()))
                if (diff > 0) {
                    val cost = db.getProductCostsMap()[p.id] ?: 0.0
                    db.saveRestockBatch(
                        RestockBatch(
                            id = FormatUtil.generateDocId("rst"),
                            batchCode = FormatUtil.generateShortCode("RST"),
                            supplierNote = I18n.pick(lang, "Quick stock adjustment", "দ্রুত স্টক সমন্বয়"),
                            itemCount = 1,
                            totalUnits = diff,
                            totalCostAmount = cost * diff,
                            items = listOf(
                                RestockBatchItem(
                                    p.id,
                                    BarcodeCipher.getEffectiveProductSku(p),
                                    p.nameEn,
                                    diff,
                                    cost,
                                    p.price,
                                    BarcodeCipher.getEffectivePriceCode(p)
                                )
                            ),
                            recordedByEmail = prefs.effectiveEmail(),
                            occurredAt = FormatUtil.todayIsoDate()
                        )
                    )
                }
                UiKit.toast(context, "${p.nameEn}: $next in stock")
                dlgRef?.dismiss()
                onDataChanged()
            }
        )
    }

    private fun showProductDetailsDialog(p: Product, unitCost: Double, lang: String) {
        val sku = BarcodeCipher.getEffectiveProductSku(p)
        val cipher = BarcodeCipher.getEffectivePriceCode(p)
        val box = UiKit.vBox(context, 4)

        val heroImg = ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setCompatBackground(roundedBg(context, UiColors.MUTED_BG, UiColors.BORDER, 1, 14))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, context.dp(190))
            contentDescription = p.nameEn
        }
        ProductImageLoader.loadInto(heroImg, p.imageUrl, 480)
        box.addView(heroImg)
        box.addSpace(context, 10)

        box.addView(UiKit.text(context, p.nameEn, 16f, UiColors.NAVY, bold = true))
        if (p.nameBn.isNotEmpty() && p.nameBn != p.nameEn) {
            box.addView(UiKit.text(context, p.nameBn, 14f, UiColors.TEXT_SECONDARY, lang = "bn"))
        }
        box.addSpace(context, 6)

        val tags = UiKit.hBox(context)
        tags.addView(UiKit.badge(context, I18n.categoryLabel(p.category, lang), UiColors.NAVY_SOFT, UiColors.NAVY))
        if (p.brand.isNotEmpty()) {
            tags.addHSpace(context, 6)
            tags.addView(UiKit.badge(context, p.brand, UiColors.GOLD_SOFT, UiColors.GOLD_FG))
        }
        box.addView(tags)
        box.addSpace(context, 8)

        val priceBox = UiKit.hBox(context).apply {
            setCompatBackground(roundedBg(context, UiColors.MUTED_BG, UiColors.BORDER, 1, 12))
            setPadding(context.dp(12), context.dp(10), context.dp(12), context.dp(10))
        }
        val pLeft = UiKit.vBox(context)
        pLeft.addView(UiKit.text(context, FormatUtil.formatBDT(p.price), 20f, UiColors.NAVY, bold = true, mono = true))
        if (p.compareAtPrice > p.price && p.compareAtPrice > 0) {
            pLeft.addView(
                UiKit.text(context, "MRP ${FormatUtil.formatBDT(p.compareAtPrice)}", 11.5f, UiColors.TEXT_MUTED, mono = true).apply {
                    paintFlags = paintFlags or android.graphics.Paint.STRIKE_THRU_TEXT_FLAG
                }
            )
        }
        priceBox.addView(pLeft, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val pRight = UiKit.vBox(context).apply { gravity = Gravity.END }
        pRight.addView(UiKit.text(context, "$sku · [$cipher]", 11f, UiColors.TEXT_SECONDARY, bold = true, mono = true))
        pRight.addView(
            UiKit.text(
                context,
                I18n.pick(lang, "${p.stock} in stock", "${p.stock} পিস স্টক"),
                12f,
                if (p.stock <= 0) UiColors.RED else if (p.stock <= 5) UiColors.ORANGE else UiColors.EMERALD,
                bold = true, lang = lang
            )
        )
        priceBox.addView(pRight)
        box.addView(priceBox)

        if (prefs.isOwnerMode && !prefs.hideProfit && unitCost > 0) {
            val margin = p.price - unitCost
            box.addSpace(context, 6)
            box.addView(
                UiKit.text(
                    context,
                    "${I18n.pick(lang, "Wholesale Cost", "ক্রয়মূল্য")}: ${FormatUtil.formatBDT(unitCost)}  ·  ${I18n.pick(lang, "Profit / unit", "লাভ / পিস")}: ${FormatUtil.formatBDT(margin)}",
                    11.5f, if (margin >= 0) UiColors.EMERALD else UiColors.RED, bold = true, mono = true
                )
            )
        }

        if (p.descriptionEn.isNotBlank() || p.descriptionBn.isNotBlank()) {
            box.addSpace(context, 10)
            box.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Product Details / Description", "পণ্যের বিবরণ"), lang))
            if (p.descriptionEn.isNotBlank()) {
                box.addView(UiKit.text(context, p.descriptionEn.trim(), 12.5f, UiColors.TEXT_PRIMARY))
            }
            if (p.descriptionBn.isNotBlank()) {
                box.addSpace(context, 4)
                box.addView(UiKit.text(context, p.descriptionBn.trim(), 12.5f, UiColors.TEXT_SECONDARY, lang = "bn"))
            }
        }

        var dlgRef: android.app.Dialog? = null
        box.addSpace(context, 12)
        val act1 = UiKit.hBox(context)
        act1.addView(
            UiKit.goldBtn(context, I18n.pick(lang, "Sell", "বিক্রয়"), minHeightDp = 44) {
                dlgRef?.dismiss()
                onSellProduct(p)
            },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = context.dp(6) }
        )
        act1.addView(
            UiKit.navyBtn(context, I18n.pick(lang, "Edit", "এডিট"), minHeightDp = 44) {
                dlgRef?.dismiss()
                showProductDialog(p, lang)
            },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        box.addView(act1)
        box.addSpace(context, 6)
        val act2 = UiKit.hBox(context)
        act2.addView(
            UiKit.outlineBtn(context, I18n.pick(lang, "Label PNG", "লেবেল PNG"), minHeightDp = 44) {
                dlgRef?.dismiss()
                showBarcodeStickerDialog(p, lang)
            },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (onPrintA4ForProduct != null) rightMargin = context.dp(6)
            }
        )
        if (onPrintA4ForProduct != null) {
            act2.addView(
                UiKit.softBtn(context, I18n.pick(lang, "A4 PDF", "A4 PDF"), UiColors.NAVY_SOFT, UiColors.NAVY, minHeightDp = 44) {
                    dlgRef?.dismiss()
                    onPrintA4ForProduct.invoke(p)
                },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            )
        }
        box.addView(act2)

        dlgRef = UiKit.showThemedDialog(
            context = context,
            title = I18n.pick(lang, "Product Details", "পণ্যের বিবরণ"),
            bodyView = ScrollView(context).apply { addView(box) },
            negativeLabel = I18n.pick(lang, "Close", "বন্ধ"),
            lang = lang
        )
    }

    private fun showBarcodeStickerDialog(p: Product, lang: String) {
        val sku = BarcodeCipher.getEffectiveProductSku(p)
        val cipher = BarcodeCipher.getEffectivePriceCode(p)
        val bmp = BarcodeCipher.renderStickerBitmap(I18n.SHOP_NAME_EN, p.nameEn, sku, cipher)

        val box = UiKit.vBox(context, 6)
        box.addView(ImageView(context).apply {
            setImageBitmap(bmp)
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        })
        box.addSpace(context, 8)
        box.addView(UiKit.text(context, "SKU: $sku  ·  Cipher: $cipher  ·  ${FormatUtil.formatBDT(p.price)}", 12f, UiColors.TEXT_SECONDARY, mono = true).apply { gravity = Gravity.CENTER })
        box.addSpace(context, 10)
        val bRow = UiKit.hBox(context)
        bRow.addView(UiKit.goldBtn(context, I18n.pick(lang, "Save PNG", "PNG সেভ")) {
            saveStickerPng(bmp, sku)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = context.dp(6) })
        bRow.addView(UiKit.outlineBtn(context, I18n.pick(lang, "Copy SKU", "SKU কপি")) {
            UiKit.copyToClipboard(context, "SKU", "$sku ($cipher)")
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        box.addView(bRow)

        if (onPrintA4ForProduct != null) {
            box.addSpace(context, 6)
            box.addView(UiKit.navyBtn(context, I18n.pick(lang, "Add to A4 Barcode Sheet PDF", "A4 বারকোড শিটে যোগ করুন")) {
                onPrintA4ForProduct.invoke(p)
            })
        }

        UiKit.showThemedDialog(
            context = context,
            title = p.nameEn,
            bodyView = box,
            positiveLabel = I18n.pick(lang, "Close", "বন্ধ"),
            lang = lang
        )
    }

    private fun saveStickerPng(bmp: Bitmap, sku: String) {
        try {
            val dir = File(context.getExternalFilesDir(null) ?: context.filesDir, "stickers")
            dir.mkdirs()
            val file = File(dir, "$sku.png")
            FileOutputStream(file).use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            UiKit.toast(context, "Saved: ${file.name}")
        } catch (e: Exception) {
            UiKit.toast(context, "Save failed: ${e.message}")
        }
    }

    private fun defaultImageKeyForCategory(cat: String): String = when (cat) {
        "chargers" -> "key:fast_charger"
        "headphones" -> "key:earphones"
        "memory_cards" -> "key:memory_card"
        "batteries" -> "key:battery"
        "sim_cards" -> "key:sim_packs"
        else -> "key:accessories"
    }

    private fun showProductDialog(existing: Product?, lang: String, initialSku: String? = null) {
        val costs = db.getProductCostsMap()
        val box = UiKit.vBox(context, 4)
        var selectedImageUrl = existing?.imageUrl ?: ""
        var selCat = existing?.category ?: "accessories"
        var compressingImage = false
        val mainHandler = Handler(Looper.getMainLooper())
        val imgExec = Executors.newSingleThreadExecutor()

        // Photo Picker section
        val photoRow = UiKit.hBox(context).apply {
            setCompatBackground(roundedBg(context, UiColors.MUTED_BG, UiColors.BORDER, 1, 12))
            setPadding(context.dp(10), context.dp(10), context.dp(10), context.dp(10))
        }
        val previewIv = ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setCompatBackground(roundedBg(context, UiColors.WHITE, UiColors.BORDER, 1, 10))
            layoutParams = LinearLayout.LayoutParams(context.dp(68), context.dp(68)).apply { rightMargin = context.dp(12) }
            contentDescription = I18n.pick(lang, "Product Photo", "পণ্যের ছবি")
        }
        ProductImageLoader.loadInto(previewIv, selectedImageUrl.ifEmpty { defaultImageKeyForCategory(selCat) }, 220)
        photoRow.addView(previewIv)

        val photoRight = UiKit.vBox(context)
        val photoStatusTv = UiKit.text(
            context,
            when {
                selectedImageUrl.startsWith("data:image/") -> I18n.pick(lang, "Custom photo ready to sync", "ছবি সিঙ্ক করার জন্য প্রস্তুত")
                selectedImageUrl.startsWith("http") -> I18n.pick(lang, "Web photo synced", "ওয়েব ছবি যুক্ত আছে")
                else -> I18n.pick(lang, "Add a photo (auto-compressed)", "ছবি যোগ করুন (অটো-কম্প্রেস)")
            },
            11f, UiColors.TEXT_SECONDARY, lang = lang, maxLines = 2
        )
        photoRight.addView(photoStatusTv)
        photoRight.addSpace(context, 6)
        val pBtnRow = UiKit.hBox(context)
        val chooseBtn = UiKit.goldBtn(context, I18n.pick(lang, "Choose Photo", "ছবি বাছুন"), minHeightDp = 40) {
            val picker = onPickImage
            if (picker == null) {
                UiKit.toast(context, I18n.pick(lang, "Photo picker unavailable.", "ছবি বাছাই চালু নেই।"))
                return@goldBtn
            }
            picker { uri ->
                if (uri == null) return@picker
                compressingImage = true
                photoStatusTv.text = I18n.pick(lang, "Compressing photo...", "ছবি ছোট করা হচ্ছে...")
                imgExec.execute {
                    val dataUrl = ProductImageLoader.compressUriToDataUrl(context, uri)
                    mainHandler.post {
                        compressingImage = false
                        if (dataUrl != null) {
                            selectedImageUrl = dataUrl
                            ProductImageLoader.loadInto(previewIv, dataUrl, 220)
                            val kb = (dataUrl.length * 3 / 4) / 1024
                            photoStatusTv.text = I18n.pick(lang, "Photo ready (~${kb}KB · syncs to web)", "ছবি প্রস্তুত (~${kb}KB)")
                        } else {
                            photoStatusTv.text = I18n.pick(lang, "Could not read image. Try another.", "ছবি পড়া যায়নি। অন্য ছবি দিন।")
                        }
                    }
                }
            }
        }
        pBtnRow.addView(chooseBtn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = context.dp(6) })
        pBtnRow.addView(UiKit.outlineBtn(context, I18n.pick(lang, "Clear", "মুছুন"), minHeightDp = 40) {
            selectedImageUrl = defaultImageKeyForCategory(selCat)
            ProductImageLoader.loadInto(previewIv, selectedImageUrl, 220)
            photoStatusTv.text = I18n.pick(lang, "Using default category icon", "ডিফল্ট আইকন ব্যবহৃত")
        })
        photoRight.addView(pBtnRow)
        photoRow.addView(photoRight, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        box.addView(photoRow)
        box.addSpace(context, 6)

        val nameEnEt = UiKit.input(context, I18n.pick(lang, "Product Name (EN) *", "পণ্যের নাম (EN) *"), existing?.nameEn ?: "")
        val nameBnEt = UiKit.input(context, "পণ্যের নাম (BN)", existing?.nameBn ?: "")
        val brandEt = UiKit.input(context, I18n.pick(lang, "Brand (e.g. Anker, SanDisk)", "ব্র্যান্ড"), existing?.brand ?: "")
        val descEnEt = UiKit.input(
            context,
            I18n.pick(lang, "Short description, specs, warranty...", "পণ্যের বিবরণ, স্পেস, ওয়ারেন্টি..."),
            existing?.descriptionEn ?: ""
        ).apply {
            isSingleLine = false
            minLines = 2
            maxLines = 4
            gravity = Gravity.TOP or Gravity.START
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        }
        val descBnEt = UiKit.input(
            context,
            "পণ্যের বিস্তারিত বিবরণ (বাংলায়, ঐচ্ছিক)",
            existing?.descriptionBn ?: ""
        ).apply {
            isSingleLine = false
            minLines = 2
            maxLines = 4
            gravity = Gravity.TOP or Gravity.START
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        }
        val priceEt = UiKit.input(context, "650", existing?.price?.toInt()?.toString() ?: "", InputType.TYPE_CLASS_NUMBER, mono = true)
        val mrpEt = UiKit.input(
            context,
            "850 (optional)",
            if (existing != null && existing.compareAtPrice > 0) existing.compareAtPrice.toInt().toString() else "",
            InputType.TYPE_CLASS_NUMBER, mono = true
        )
        val costEt = UiKit.input(context, "440", (if (existing != null) costs[existing.id] ?: 0.0 else 0.0).toInt().toString(), InputType.TYPE_CLASS_NUMBER, mono = true)
        val stockEt = UiKit.input(context, "10", existing?.stock?.toString() ?: "10", InputType.TYPE_CLASS_NUMBER, mono = true)
        val skuEt = UiKit.input(
            context, "AT-XXXXXX",
            initialSku ?: existing?.sku?.ifEmpty { BarcodeCipher.generateProductSku() } ?: BarcodeCipher.generateProductSku(),
            mono = true
        )
        val cipherPreview = UiKit.badge(
            context,
            "Cipher: ${BarcodeCipher.encodePriceCode(FormatUtil.parseDouble(priceEt.text.toString()))}",
            UiColors.GOLD_SOFT, UiColors.NAVY, mono = true
        )
        priceEt.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                cipherPreview.text = "Cipher: ${BarcodeCipher.encodePriceCode(FormatUtil.parseDouble(s?.toString()))}"
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        box.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Category", "ক্যাটাগরি"), lang))
        val catScroll = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false }
        val catRow = UiKit.hBox(context)
        val catViews = ArrayList<TextView>()
        I18n.PRODUCT_CATEGORIES.forEachIndexed { idx, cat ->
            val tv = UiKit.chip(context, I18n.categoryLabel(cat, lang), selCat == cat) {
                selCat = cat
                if (selectedImageUrl.isEmpty() || selectedImageUrl.startsWith("key:")) {
                    ProductImageLoader.loadInto(previewIv, defaultImageKeyForCategory(selCat), 220)
                }
                catViews.forEachIndexed { i, v ->
                    val a = I18n.PRODUCT_CATEGORIES[i] == selCat
                    v.setTextColor(if (a) UiColors.BTN_PRIMARY_FG else UiColors.TEXT_SECONDARY)
                    v.paint.isFakeBoldText = a
                    v.setCompatBackground(roundedBg(context, if (a) UiColors.BTN_PRIMARY_BG else UiColors.WHITE, if (a) UiColors.BTN_PRIMARY_BG else UiColors.BORDER, 1, 20))
                }
            }
            catViews.add(tv)
            catRow.addView(tv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { if (idx > 0) leftMargin = context.dp(5) })
        }
        catScroll.addView(catRow)
        box.addView(catScroll)

        box.addView(UiKit.fieldLabel(context, "Name (EN) *", lang)); box.addView(nameEnEt)
        box.addView(UiKit.fieldLabel(context, "Name (BN)", lang)); box.addView(nameBnEt)
        box.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Brand", "ব্র্যান্ড"), lang)); box.addView(brandEt)

        val pRow = UiKit.hBox(context)
        val pCol = UiKit.vBox(context).apply {
            addView(UiKit.fieldLabel(context, I18n.pick(lang, "Sell Price (৳) *", "বিক্রয়মূল্য (৳) *"), lang))
            addView(priceEt)
        }
        val mCol = UiKit.vBox(context).apply {
            addView(UiKit.fieldLabel(context, I18n.pick(lang, "Compare MRP (৳)", "আগের দাম (৳)"), lang))
            addView(mrpEt)
        }
        pRow.addView(pCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = context.dp(8) })
        pRow.addView(mCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        box.addView(pRow)

        val sRow = UiKit.hBox(context)
        val sCol = UiKit.vBox(context).apply {
            addView(UiKit.fieldLabel(context, I18n.pick(lang, "Stock Qty", "স্টক পরিমাণ"), lang))
            addView(stockEt)
        }
        sRow.addView(sCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            if (prefs.isOwnerMode) rightMargin = context.dp(8)
        })
        if (prefs.isOwnerMode) {
            val cCol = UiKit.vBox(context).apply {
                addView(UiKit.fieldLabel(context, I18n.pick(lang, "Wholesale Cost (৳)", "ক্রয়মূল্য (৳)"), lang))
                addView(costEt)
            }
            sRow.addView(cCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        box.addView(sRow)
        box.addSpace(context, 6)
        box.addView(cipherPreview)

        box.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Details / Description (EN)", "পণ্যের বিবরণ (EN)"), lang))
        box.addView(descEnEt)
        box.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Details / Description (BN)", "পণ্যের বিবরণ (BN)"), lang))
        box.addView(descBnEt)

        box.addView(UiKit.fieldLabel(context, "SKU / Barcode", lang))
        val skuRow = UiKit.hBox(context)
        skuRow.addView(skuEt, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = context.dp(6) })
        skuRow.addView(UiKit.outlineBtn(context, I18n.pick(lang, "New", "নতুন"), minHeightDp = 44) {
            skuEt.setText(BarcodeCipher.generateProductSku())
        })
        box.addView(skuRow)

        UiKit.showThemedDialog(
            context = context,
            title = if (existing == null) I18n.pick(lang, "Add Product", "নতুন পণ্য") else I18n.pick(lang, "Edit Product", "পণ্য আপডেট"),
            bodyView = ScrollView(context).apply { addView(box) },
            positiveLabel = I18n.pick(lang, "Save", "সেভ"),
            negativeLabel = I18n.pick(lang, "Cancel", "বাতিল"),
            neutralLabel = if (existing != null) I18n.pick(lang, "Delete", "মুছুন") else null,
            lang = lang,
            onPositive = {
                if (compressingImage) {
                    UiKit.toast(context, I18n.pick(lang, "Please wait for photo compression.", "ছবি প্রস্তুত হচ্ছে, একটু অপেক্ষা করুন।"))
                    return@showThemedDialog
                }
                val nEn = FormatUtil.clampString(nameEnEt.text.toString(), 120)
                if (nEn.isEmpty()) {
                    UiKit.toast(context, I18n.pick(lang, "Product name required.", "পণ্যের নাম দিন।"))
                    return@showThemedDialog
                }
                val nBn = FormatUtil.clampString(nameBnEt.text.toString(), 120).ifEmpty { nEn }
                val price = FormatUtil.clampPositive(FormatUtil.parseDouble(priceEt.text.toString()))
                val mrp = FormatUtil.clampPositive(FormatUtil.parseDouble(mrpEt.text.toString()))
                val stock = FormatUtil.parseInt(stockEt.text.toString()).coerceAtLeast(0)
                val id = existing?.id ?: FormatUtil.generateDocId("prod")
                val sku = FormatUtil.clampString(skuEt.text.toString().uppercase(), 24).ifEmpty { BarcodeCipher.generateProductSku() }
                val pCode = BarcodeCipher.encodePriceCode(price)
                val finalImg = selectedImageUrl.ifEmpty { defaultImageKeyForCategory(selCat) }
                db.saveProduct(
                    Product(
                        id, nEn, nBn, selCat,
                        FormatUtil.clampString(descEnEt.text.toString(), 400),
                        FormatUtil.clampString(descBnEt.text.toString(), 400),
                        price, 0.0, stock, finalImg,
                        sku, pCode, FormatUtil.clampString(brandEt.text.toString(), 60),
                        mrp, existing?.active ?: true
                    )
                )
                if (prefs.isOwnerMode) {
                    db.saveProductCost(ProductCost(id, FormatUtil.clampPositive(FormatUtil.parseDouble(costEt.text.toString())), prefs.effectiveEmail()))
                }
                imgExec.shutdown()
                UiKit.toast(context, I18n.pick(lang, "Saved!", "সেভ হয়েছে!"))
                onDataChanged()
            },
            onNegative = { imgExec.shutdown() },
            onNeutral = if (existing != null) {
                {
                    imgExec.shutdown()
                    UiKit.confirmDelete(context, lang, existing.nameEn) {
                        db.deleteProduct(existing.id)
                        onDataChanged()
                    }
                }
            } else null
        )
    }

    private fun showSortDialog(lang: String) {
        val options = listOf(
            "name_asc" to I18n.pick(lang, "Name (A → Z)", "নাম (A → Z)"),
            "stock_asc" to I18n.pick(lang, "Stock (Low → High)", "স্টক (কম → বেশি)"),
            "stock_desc" to I18n.pick(lang, "Stock (High → Low)", "স্টক (বেশি → কম)"),
            "price_asc" to I18n.pick(lang, "Price (Low → High)", "দাম (কম → বেশি)"),
            "price_desc" to I18n.pick(lang, "Price (High → Low)", "দাম (বেশি → কম)"),
            "value_desc" to I18n.pick(lang, "Stock Value (High → Low)", "স্টক মূল্য (বেশি → কম)")
        )
        val box = UiKit.vBox(context, 2)
        var dlgRef: android.app.Dialog? = null
        options.forEach { (key, label) ->
            val active = sortBy == key
            val row = UiKit.softBtn(
                context,
                if (active) "✓  $label" else label,
                if (active) UiColors.GOLD_SOFT else UiColors.MUTED_BG,
                if (active) UiColors.GOLD_FG else UiColors.NAVY,
                minHeightDp = 44
            ) {
                sortBy = key
                dlgRef?.dismiss()
                onDataChanged()
            }
            box.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = context.dp(6) })
        }
        dlgRef = UiKit.showThemedDialog(
            context = context,
            title = I18n.pick(lang, "Sort Inventory", "তালিকা সাজান"),
            bodyView = box,
            negativeLabel = I18n.pick(lang, "Cancel", "বাতিল"),
            lang = lang
        )
    }

    private fun sortLabel(key: String, lang: String): String = when (key) {
        "stock_asc" -> I18n.pick(lang, "Stock ↑", "স্টক ↑")
        "stock_desc" -> I18n.pick(lang, "Stock ↓", "স্টক ↓")
        "price_asc" -> I18n.pick(lang, "Price ↑", "দাম ↑")
        "price_desc" -> I18n.pick(lang, "Price ↓", "দাম ↓")
        "value_desc" -> I18n.pick(lang, "Value ↓", "মূল্য ↓")
        else -> I18n.pick(lang, "A–Z", "A–Z")
    }

    private fun heroStat(label: String, value: String, color: Int): LinearLayout = UiKit.vBox(context).apply {
        gravity = Gravity.CENTER
        addView(UiKit.text(context, value, 19f, color, bold = true, mono = true))
        addView(UiKit.text(context, label, 10.5f, Color.parseColor("#CBD5E1"), bold = true))
    }

    private fun heroDivider(): View = View(context).apply {
        setBackgroundColor(Color.parseColor("#28466E"))
    }

    private fun heroFilterPill(label: String, active: Boolean, accent: Int, onClick: () -> Unit): TextView =
        TextView(context).apply {
            text = label
            gravity = Gravity.CENTER
            textSize = 11.5f
            setTextColor(if (active) Color.WHITE else Color.parseColor("#E2E8F0"))
            paint.isFakeBoldText = true
            setCompatBackground(
                roundedBg(
                    context,
                    if (active) accent else Color.parseColor("#1B375E"),
                    if (active) accent else Color.parseColor("#2F4E7A"),
                    1, 12
                )
            )
            minHeight = context.dp(40)
            setPadding(context.dp(8), context.dp(6), context.dp(8), context.dp(6))
            isClickable = true
            setOnClickListener { onClick() }
        }

    private fun exportInventoryCsv(products: List<Product>, costsMap: Map<String, Double>) {
        if (products.isEmpty()) {
            UiKit.toast(context, I18n.pick(prefs.lang, "No products to export.", "কোনো পণ্য নেই।"))
            return
        }
        val clean = { s: String -> "\"" + s.replace("\"", "\"\"") + "\"" }
        val sb = StringBuilder("SKU,Name,Category,Brand,Cipher,Stock,SellPrice,CostPrice,StockValue\n")
        for (p in products) {
            val sku = BarcodeCipher.getEffectiveProductSku(p)
            val cipher = BarcodeCipher.getEffectivePriceCode(p)
            val cost = if (prefs.isOwnerMode) (costsMap[p.id] ?: 0.0) else 0.0
            sb.append("$sku,${clean(p.nameEn)},${p.category},${clean(p.brand)},$cipher,${p.stock},${p.price},$cost,${p.price * p.stock}\n")
        }
        UiKit.shareText(context, "Asfi Telecom Inventory CSV", sb.toString())
    }
}
