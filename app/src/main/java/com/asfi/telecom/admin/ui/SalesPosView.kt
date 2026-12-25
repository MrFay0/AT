package com.asfi.telecom.admin.ui

import android.content.Context
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import com.asfi.telecom.admin.data.AsfiDbHelper
import com.asfi.telecom.admin.data.SessionPrefs
import com.asfi.telecom.admin.data.StarterCatalog
import com.asfi.telecom.admin.model.CustomerDue
import com.asfi.telecom.admin.model.FormatUtil
import com.asfi.telecom.admin.model.PosCartItem
import com.asfi.telecom.admin.model.Product
import com.asfi.telecom.admin.model.SaleProfitLog
import com.asfi.telecom.admin.model.SaleProfitLogItem
import com.asfi.telecom.admin.model.Transaction
import com.asfi.telecom.admin.util.BarcodeCipher
import com.asfi.telecom.admin.util.I18n

class SalesPosScreen(
    private val context: Context,
    private val db: AsfiDbHelper,
    private val prefs: SessionPrefs,
    private val onDataChanged: () -> Unit,
    private val onOpenScanner: () -> Unit = {}
) {
    private var mode = "counter" // counter | manual
    private var searchText = ""
    private val cart = ArrayList<PosCartItem>()
    private var paymentMode = "full" // full | partial | due
    private var method = "cash" // cash | bkash | nagad
    private var manualType = "sale" // sale | repair_income | other_income
    private var lastReceipt: Pair<String, String>? = null

    fun handleScannedCode(rawCode: String): Boolean {
        val code = rawCode.trim()
        if (code.isEmpty()) return false
        mode = "counter"
        val exact = db.getProducts().firstOrNull {
            BarcodeCipher.getEffectiveProductSku(it).equals(code, ignoreCase = true)
        }
        return if (exact != null) {
            addToCart(exact)
            searchText = ""
            UiKit.toast(context, "+1 ${if (prefs.lang == "bn") exact.nameBn else exact.nameEn}")
            onDataChanged()
            true
        } else {
            searchText = code
            UiKit.toast(context, I18n.pick(prefs.lang, "No exact SKU for $code", "$code এর পণ্য পাওয়া যায়নি"))
            onDataChanged()
            false
        }
    }

    fun build(): View {
        val lang = prefs.lang
        val root = UiKit.vBox(context, 14)

        val products = db.getProducts()
        val costsMap = db.getProductCostsMap()
        val pendingCount = db.pendingSyncCount()

        val head = UiKit.hBox(context)
        head.addView(
            UiKit.text(context, I18n.pick(lang, "Sales & POS", "বিক্রয় ও POS"), 19f, UiColors.NAVY, bold = true, lang = lang),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        if (pendingCount > 0) {
            head.addView(UiKit.badge(context, "$pendingCount queued", UiColors.ORANGE_SOFT, UiColors.ORANGE, mono = true))
        }
        root.addView(head)
        root.addSpace(context, 10)

        // Mode switcher
        val modeRow = UiKit.hBox(context)
        modeRow.addView(UiKit.chip(context, I18n.pick(lang, "POS Counter", "কাউন্টার POS"), mode == "counter") { mode = "counter"; onDataChanged() })
        modeRow.addHSpace(context, 8)
        modeRow.addView(UiKit.chip(context, I18n.pick(lang, "Manual Entry", "ম্যানুয়াল এন্ট্রি"), mode == "manual") { mode = "manual"; onDataChanged() })
        root.addView(modeRow)
        root.addSpace(context, 12)

        // Last receipt banner
        lastReceipt?.let { (phone, text) ->
            val rCard = UiKit.card(context, 12, UiColors.EMERALD_SOFT, UiColors.EMERALD)
            rCard.addView(UiKit.text(context, I18n.pick(lang, "Sale saved! Receipt ready.", "বিক্রয় সংরক্ষিত! রসিদ প্রস্তুত।"), 13f, UiColors.EMERALD, bold = true, lang = lang))
            rCard.addSpace(context, 6)
            val bRow = UiKit.hBox(context)
            bRow.addView(UiKit.navyBtn(context, I18n.pick(lang, "WhatsApp", "হোয়াটসঅ্যাপ")) { UiKit.shareWhatsApp(context, phone, text) }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = context.dp(6) })
            bRow.addView(UiKit.outlineBtn(context, I18n.pick(lang, "Copy", "কপি")) { UiKit.copyToClipboard(context, "Receipt", text) }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = context.dp(6) })
            bRow.addView(UiKit.outlineBtn(context, "×") { lastReceipt = null; onDataChanged() })
            rCard.addView(bRow)
            root.addView(rCard)
        }

        if (mode == "counter") {
            buildCounterMode(root, products, costsMap, lang)
        } else {
            buildManualMode(root, lang)
        }

        // Recent sales list
        val recent = db.getTransactions().filter { it.type != "expense" }.take(10)
        root.addSpace(context, 10)
        root.addView(UiKit.text(context, I18n.pick(lang, "Recent Sales & Income", "সাম্প্রতিক বিক্রয় ও আয়"), 14f, UiColors.NAVY, bold = true, lang = lang))
        root.addSpace(context, 8)
        if (recent.isEmpty()) {
            root.addView(UiKit.emptyState(context, I18n.pick(lang, "No sales recorded yet.", "এখনো কোনো বিক্রয় নেই।"), lang))
        } else {
            recent.forEach { tx ->
                val c = UiKit.card(context, 12)
                val row = UiKit.hBox(context)
                val left = UiKit.vBox(context)
                left.addView(UiKit.text(context, tx.title, 13f, UiColors.TEXT_PRIMARY, bold = true, lang = lang))
                left.addView(UiKit.text(context, "${tx.occurredAt} · ${I18n.paymentMethodLabel(tx.paymentMethod, lang)}" + if (tx.customerName.isNotEmpty()) " · ${tx.customerName}" else "", 11f, UiColors.TEXT_MUTED, lang = lang))
                row.addView(left, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                row.addView(UiKit.text(context, FormatUtil.formatBDT(tx.amount), 14f, UiColors.EMERALD, bold = true, mono = true))
                row.addHSpace(context, 6)
                row.addView(UiKit.dangerBtn(context, "×") {
                    UiKit.confirmDelete(context, lang, tx.title) {
                        db.deleteTransaction(tx.id)
                        onDataChanged()
                    }
                })
                c.addView(row)
                root.addView(c)
            }
        }
        return root
    }

    private fun buildCounterMode(root: LinearLayout, products: List<Product>, costsMap: Map<String, Double>, lang: String) {
        // Barcode / SKU / Name Search Bar + Camera Scanner
        val searchCard = UiKit.card(context, 12)
        val searchEt = UiKit.input(context, I18n.pick(lang, "Search SKU (AT-330650), name or brand...", "SKU, নাম বা ব্র্যান্ড খুঁজুন..."), searchText)
        val sRow = UiKit.hBox(context)
        sRow.addView(searchEt, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = context.dp(6) })
        sRow.addView(UiKit.outlineBtn(context, I18n.pick(lang, "Find", "খুঁজুন")) {
            val q = searchEt.text.toString().trim()
            searchText = q
            val exact = products.firstOrNull {
                BarcodeCipher.getEffectiveProductSku(it).equals(q, ignoreCase = true)
            }
            if (exact != null) {
                addToCart(exact)
                searchText = ""
                UiKit.toast(context, "+1 ${exact.nameEn}")
            }
            onDataChanged()
        })
        searchCard.addView(sRow)
        searchCard.addSpace(context, 8)
        searchCard.addView(UiKit.goldBtn(context, I18n.pick(lang, "Scan Barcode with Camera", "ক্যামেরা দিয়ে বারকোড স্ক্যান")) {
            onOpenScanner()
        })
        root.addView(searchCard)

        // Cart Summary Card
        if (cart.isNotEmpty()) {
            val cartCard = UiKit.card(context, 14, UiColors.WHITE, UiColors.NAVY)
            val cHead = UiKit.hBox(context)
            cHead.addView(UiKit.text(context, I18n.pick(lang, "Active Cart (${cart.sumOf { it.qty }} items)", "কার্ট (${cart.sumOf { it.qty }}টি)"), 14f, UiColors.NAVY, bold = true, lang = lang), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            cHead.addView(UiKit.outlineBtn(context, I18n.pick(lang, "Clear", "মুছুন")) { cart.clear(); onDataChanged() })
            cartCard.addView(cHead)
            cartCard.addView(UiKit.divider(context))

            for (item in ArrayList(cart)) {
                val pName = if (lang == "bn") item.product.nameBn else item.product.nameEn
                val line = UiKit.hBox(context)
                val info = UiKit.vBox(context)
                info.addView(UiKit.text(context, pName, 12f, UiColors.TEXT_PRIMARY, bold = true, lang = lang))
                info.addView(UiKit.text(context, "${BarcodeCipher.getEffectiveProductSku(item.product)} · ${BarcodeCipher.getEffectivePriceCode(item.product)} · ${FormatUtil.formatBDT(item.unitPrice)}", 11f, UiColors.TEXT_MUTED, mono = true))
                line.addView(info, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                line.addView(UiKit.safeButton(context, "-", UiColors.MUTED_BG, UiColors.NAVY, minHeightDp = 48, sizeSp = 16f) {
                    if (item.qty > 1) item.qty -= 1 else cart.remove(item)
                    onDataChanged()
                })
                line.addView(UiKit.text(context, " ${item.qty} ", 14f, UiColors.NAVY, bold = true, mono = true))
                line.addView(UiKit.safeButton(context, "+", UiColors.MUTED_BG, UiColors.NAVY, minHeightDp = 48, sizeSp = 16f) {
                    item.qty += 1
                    onDataChanged()
                })
                cartCard.addView(line)
                cartCard.addSpace(context, 6)
            }

            val total = cart.sumOf { it.unitPrice * it.qty }
            cartCard.addView(UiKit.divider(context))
            val tRow = UiKit.hBox(context)
            tRow.addView(UiKit.text(context, I18n.pick(lang, "Subtotal", "মোট বিল"), 14f, UiColors.TEXT_SECONDARY, bold = true, lang = lang), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            tRow.addView(UiKit.text(context, FormatUtil.formatBDT(total), 18f, UiColors.NAVY, bold = true, mono = true))
            cartCard.addView(tRow)
            cartCard.addSpace(context, 8)

            // Payment mode & method
            val pmRow = UiKit.hBox(context)
            listOf("full" to I18n.pick(lang, "Full Paid", "পূর্ণ পরিশোধ"), "partial" to I18n.pick(lang, "Partial", "আংশিক"), "due" to I18n.pick(lang, "Due", "বাকি")).forEachIndexed { idx, (id, lbl) ->
                pmRow.addView(UiKit.chip(context, lbl, paymentMode == id) { paymentMode = id; onDataChanged() }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { if (idx > 0) leftMargin = context.dp(6) })
            }
            cartCard.addView(pmRow)
            cartCard.addSpace(context, 6)

            val mRow = UiKit.hBox(context)
            listOf("cash" to I18n.pick(lang, "Cash", "নগদ"), "bkash" to "bKash", "nagad" to "Nagad").forEachIndexed { idx, (id, lbl) ->
                mRow.addView(UiKit.chip(context, lbl, method == id) { method = id; onDataChanged() }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { if (idx > 0) leftMargin = context.dp(6) })
            }
            cartCard.addView(mRow)

            val paidEt: EditText? = if (paymentMode == "partial") {
                cartCard.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Paid Now (৳)", "নগদ জমা (৳)"), lang))
                UiKit.input(context, "0", "", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL, mono = true).also { cartCard.addView(it) }
            } else null

            val custEt = UiKit.input(context, I18n.pick(lang, "Customer Name (required for due)", "ক্রেতার নাম")).also {
                cartCard.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Customer Name", "ক্রেতার নাম"), lang))
                cartCard.addView(it)
            }
            val phoneEt = UiKit.input(context, "017XXXXXXXX", "", InputType.TYPE_CLASS_PHONE, mono = true).also {
                cartCard.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Mobile Number", "মোবাইল নম্বর"), lang))
                cartCard.addView(it)
            }

            cartCard.addSpace(context, 10)
            cartCard.addView(UiKit.goldBtn(context, I18n.pick(lang, "Complete Sale · ${FormatUtil.formatBDT(total)}", "বিক্রয় নিশ্চিত · ${FormatUtil.formatBDT(total)}")) {
                val paidNow = when (paymentMode) {
                    "full" -> total
                    "due" -> 0.0
                    else -> FormatUtil.clampPositive(FormatUtil.parseDouble(paidEt?.text?.toString()), total)
                }
                val dueAmt = (total - paidNow).coerceAtLeast(0.0)
                val cleanCust = FormatUtil.clampString(custEt.text.toString(), 100)
                val cleanPhone = FormatUtil.clampString(phoneEt.text.toString(), 20)
                if (dueAmt > 0 && (cleanCust.isEmpty() || !FormatUtil.PHONE_REGEX.matches(cleanPhone))) {
                    UiKit.toast(context, I18n.pick(lang, "Enter valid customer name & phone for due.", "বাকির জন্য নাম ও সঠিক মোবাইল নম্বর দিন।"))
                    return@goldBtn
                }
                commitCartSale(total, paidNow, dueAmt, cleanCust, cleanPhone, costsMap)
            })
            root.addView(cartCard)
        }

        // Product Picker List
        val q = searchText.trim().lowercase()
        val filtered = products.filter {
            q.isEmpty() ||
                it.nameEn.lowercase().contains(q) ||
                it.nameBn.lowercase().contains(q) ||
                it.brand.lowercase().contains(q) ||
                BarcodeCipher.getEffectiveProductSku(it).lowercase().contains(q)
        }
        root.addView(UiKit.text(context, I18n.pick(lang, "Tap Product to Add (${filtered.size})", "পণ্য যোগ করতে ট্যাপ করুন (${filtered.size})"), 13f, UiColors.TEXT_SECONDARY, bold = true, lang = lang))
        root.addSpace(context, 6)
        filtered.forEach { p ->
            val pCard = UiKit.card(context, 10)
            pCard.isClickable = true
            pCard.setOnClickListener {
                addToCart(p)
                UiKit.toast(context, "+1 ${if (lang == "bn") p.nameBn else p.nameEn}")
                onDataChanged()
            }
            val row = UiKit.hBox(context)
            val img = ImageView(context).apply {
                setImageResource(StarterCatalog.resolveDrawableRes(p.imageUrl))
                scaleType = ImageView.ScaleType.CENTER_CROP
                layoutParams = LinearLayout.LayoutParams(context.dp(52), context.dp(52)).apply { rightMargin = context.dp(10) }
            }
            row.addView(img)
            val info = UiKit.vBox(context)
            info.addView(UiKit.text(context, if (lang == "bn") p.nameBn else p.nameEn, 13f, UiColors.TEXT_PRIMARY, bold = true, lang = lang))
            info.addView(UiKit.text(context, "${BarcodeCipher.getEffectiveProductSku(p)} · ${BarcodeCipher.getEffectivePriceCode(p)} · Stock: ${p.stock}", 11f, if (p.stock <= 5) UiColors.ORANGE else UiColors.TEXT_MUTED, mono = true))
            row.addView(info, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(UiKit.text(context, FormatUtil.formatBDT(p.price), 14f, UiColors.NAVY, bold = true, mono = true))
            pCard.addView(row)
            root.addView(pCard)
        }
    }

    private fun buildManualMode(root: LinearLayout, lang: String) {
        val card = UiKit.card(context, 14)
        val tRow = UiKit.hBox(context)
        listOf("sale" to I18n.pick(lang, "Sale", "বিক্রয়"), "repair_income" to I18n.pick(lang, "Repair", "সার্ভিসিং"), "other_income" to I18n.pick(lang, "Other", "অন্যান্য")).forEachIndexed { idx, (id, lbl) ->
            tRow.addView(UiKit.chip(context, lbl, manualType == id) { manualType = id; onDataChanged() }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { if (idx > 0) leftMargin = context.dp(6) })
        }
        card.addView(tRow)

        card.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Item / Service Description *", "বিবরণ *"), lang))
        val titleEt = UiKit.input(context, I18n.pick(lang, "e.g. Display replacement Samsung A14", "যেমন: ডিসপ্লে পরিবর্তন"))
        card.addView(titleEt)

        card.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Total Amount (৳) *", "মোট টাকা (৳) *"), lang))
        val amtEt = UiKit.input(context, "0", "", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL, mono = true)
        card.addView(amtEt)

        card.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Payment Method", "পেমেন্ট মাধ্যম"), lang))
        val mRow = UiKit.hBox(context)
        listOf("cash" to I18n.pick(lang, "Cash", "নগদ"), "bkash" to "bKash", "nagad" to "Nagad", "due" to I18n.pick(lang, "Due", "বাকি")).forEachIndexed { idx, (id, lbl) ->
            mRow.addView(UiKit.chip(context, lbl, method == id) { method = id; onDataChanged() }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { if (idx > 0) leftMargin = context.dp(6) })
        }
        card.addView(mRow)

        card.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Customer Name", "ক্রেতার নাম"), lang))
        val custEt = UiKit.input(context, I18n.pick(lang, "Optional (required for due)", "ঐচ্ছিক"))
        card.addView(custEt)

        card.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Mobile Number", "মোবাইল নম্বর"), lang))
        val phoneEt = UiKit.input(context, "017XXXXXXXX", "", InputType.TYPE_CLASS_PHONE, mono = true)
        card.addView(phoneEt)

        card.addSpace(context, 12)
        card.addView(UiKit.goldBtn(context, I18n.pick(lang, "Save Income Entry", "আয় সেভ করুন")) {
            val cleanTitle = FormatUtil.clampString(titleEt.text.toString(), 140)
            val amt = FormatUtil.clampPositive(FormatUtil.parseDouble(amtEt.text.toString()))
            val cleanCust = FormatUtil.clampString(custEt.text.toString(), 100)
            val cleanPhone = FormatUtil.clampString(phoneEt.text.toString(), 20)
            if (cleanTitle.isEmpty() || amt <= 0) {
                UiKit.toast(context, I18n.pick(lang, "Enter description and positive amount.", "বিবরণ ও সঠিক টাকার পরিমাণ দিন।"))
                return@goldBtn
            }
            if (method == "due" && (cleanCust.isEmpty() || !FormatUtil.PHONE_REGEX.matches(cleanPhone))) {
                UiKit.toast(context, I18n.pick(lang, "Valid name & phone required for Due.", "বাকির জন্য নাম ও সঠিক ফোন দিন।"))
                return@goldBtn
            }
            val today = FormatUtil.todayIsoDate()
            if (method == "due") {
                db.saveDue(
                    CustomerDue(
                        id = FormatUtil.generateDocId("due"),
                        customerName = cleanCust,
                        phone = cleanPhone,
                        description = cleanTitle,
                        totalAmount = amt,
                        paidAmount = 0.0,
                        dueAmount = amt,
                        status = "unpaid"
                    )
                )
                lastReceipt = cleanPhone to I18n.formatSaleReceipt(lang, cleanTitle, amt, 0.0, amt, "due", today, cleanCust)
            } else {
                db.saveTransaction(
                    Transaction(
                        id = FormatUtil.generateDocId("tx"),
                        type = manualType,
                        category = manualType,
                        title = cleanTitle,
                        amount = amt,
                        paymentMethod = method,
                        customerName = cleanCust,
                        phone = cleanPhone,
                        dueId = "",
                        notes = "",
                        occurredAt = today
                    )
                )
                lastReceipt = cleanPhone to I18n.formatSaleReceipt(lang, cleanTitle, amt, amt, 0.0, method, today, cleanCust)
            }
            UiKit.toast(context, I18n.pick(lang, "Saved!", "সেভ হয়েছে!"))
            onDataChanged()
        })
        root.addView(card)
    }

    private fun addToCart(p: Product) {
        val existing = cart.firstOrNull { it.product.id == p.id }
        if (existing != null) existing.qty += 1
        else cart.add(PosCartItem(p, 1, p.price))
    }

    private fun commitCartSale(
        total: Double,
        paidNow: Double,
        dueAmt: Double,
        custName: String,
        phone: String,
        costsMap: Map<String, Double>
    ) {
        val lang = prefs.lang
        val today = FormatUtil.todayIsoDate()
        val summary = FormatUtil.clampString(cart.joinToString(", ") { "${it.product.nameEn} x${it.qty}" }, 140)
        var dueId = ""
        if (dueAmt > 0) {
            dueId = FormatUtil.generateDocId("due")
            db.saveDue(
                CustomerDue(
                    id = dueId,
                    customerName = custName,
                    phone = phone,
                    description = FormatUtil.clampString(summary, 200),
                    totalAmount = total,
                    paidAmount = paidNow,
                    dueAmount = dueAmt,
                    status = if (paidNow > 0) "partial" else "unpaid"
                )
            )
        }
        var txId = ""
        if (paidNow > 0) {
            txId = FormatUtil.generateDocId("tx")
            db.saveTransaction(
                Transaction(
                    id = txId,
                    type = "sale",
                    category = "pos_barcode",
                    title = summary,
                    amount = paidNow,
                    paymentMethod = method,
                    customerName = custName,
                    phone = phone,
                    dueId = dueId,
                    notes = "",
                    occurredAt = today
                )
            )
        }

        // Decrement stock & log profit vault entry
        val profitItems = ArrayList<SaleProfitLogItem>()
        var totalCost = 0.0
        for (line in cart) {
            val fresh = db.getProducts().firstOrNull { it.id == line.product.id }
            if (fresh != null) {
                db.saveProduct(fresh.copy(stock = (fresh.stock - line.qty).coerceAtLeast(0), updatedAtIso = FormatUtil.nowIsoTimestamp()))
            }
            val unitCost = if (prefs.isOwnerMode) (costsMap[line.product.id] ?: 0.0) else -1.0
            if (unitCost >= 0) totalCost += unitCost * line.qty
            profitItems.add(
                SaleProfitLogItem(
                    productId = line.product.id,
                    sku = BarcodeCipher.getEffectiveProductSku(line.product),
                    name = line.product.nameEn,
                    qty = line.qty,
                    unitSellPrice = line.unitPrice,
                    unitCostSnapshot = unitCost
                )
            )
        }
        db.saveSaleProfitLog(
            SaleProfitLog(
                id = FormatUtil.generateDocId("plog"),
                transactionId = txId,
                occurredAt = today,
                items = profitItems,
                totalSellAmount = total,
                recordedByRole = if (prefs.isOwnerMode) "owner" else "staff",
                recordedByEmail = prefs.effectiveEmail(),
                hasCostSnapshot = prefs.isOwnerMode,
                totalCostAmount = if (prefs.isOwnerMode) totalCost else 0.0
            )
        )

        lastReceipt = phone to I18n.formatSaleReceipt(lang, summary, total, paidNow, dueAmt, if (paidNow == 0.0) "due" else method, today, custName)
        cart.clear()
        UiKit.toast(context, I18n.pick(lang, "Sale completed!", "বিক্রয় সম্পন্ন!"))
        onDataChanged()
    }
}
