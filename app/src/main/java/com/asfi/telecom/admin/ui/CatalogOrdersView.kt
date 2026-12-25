package com.asfi.telecom.admin.ui

import android.app.AlertDialog
import android.content.Context
import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import com.asfi.telecom.admin.data.AsfiDbHelper
import com.asfi.telecom.admin.data.SessionPrefs
import com.asfi.telecom.admin.data.StarterCatalog
import com.asfi.telecom.admin.model.FormatUtil
import com.asfi.telecom.admin.model.Product
import com.asfi.telecom.admin.model.ProductCost
import com.asfi.telecom.admin.model.RepairService
import com.asfi.telecom.admin.model.RepairTicket
import android.net.Uri
import android.os.Handler
import android.os.Looper
import com.asfi.telecom.admin.util.BarcodeCipher
import com.asfi.telecom.admin.util.I18n
import com.asfi.telecom.admin.util.ProductImageLoader

class CatalogOrdersScreen(
    private val context: Context,
    private val db: AsfiDbHelper,
    private val prefs: SessionPrefs,
    private val onDataChanged: () -> Unit,
    private val onPickImage: (((Uri?) -> Unit) -> Unit)? = null
) {
    private var subTab = "products" // orders | repairs | products | services
    private var warrantyFilter = "all"

    fun build(): View {
        val lang = prefs.lang
        val root = UiKit.vBox(context, 14)

        root.addView(UiKit.text(context, I18n.pick(lang, "Catalog & Orders", "পণ্য ও অর্ডার"), 19f, UiColors.NAVY, bold = true, lang = lang))
        root.addSpace(context, 10)

        val tabScroll = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false }
        val tabRow = UiKit.hBox(context)
        listOf(
            "orders" to I18n.pick(lang, "Orders", "অর্ডার"),
            "repairs" to I18n.pick(lang, "Repairs", "সার্ভিসিং"),
            "products" to I18n.pick(lang, "Products", "পণ্য"),
            "services" to I18n.pick(lang, "Services", "সার্ভিস")
        ).forEachIndexed { idx, (id, lbl) ->
            tabRow.addView(UiKit.chip(context, lbl, subTab == id) { subTab = id; onDataChanged() }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { if (idx > 0) leftMargin = context.dp(6) })
        }
        tabScroll.addView(tabRow)
        root.addView(tabScroll)
        root.addSpace(context, 12)

        when (subTab) {
            "orders" -> buildOrders(root, lang)
            "repairs" -> buildRepairs(root, lang)
            "products" -> buildProducts(root, lang)
            "services" -> buildServices(root, lang)
        }
        return root
    }

    private fun buildOrders(root: LinearLayout, lang: String) {
        val orders = db.getOrders()
        if (orders.isEmpty()) {
            root.addView(UiKit.emptyState(context, I18n.pick(lang, "No online orders yet. Pull from Cloud Sync to fetch customer orders.", "এখনো কোনো অনলাইন অর্ডার নেই।"), lang))
            return
        }
        orders.forEach { o ->
            val c = UiKit.card(context, 12)
            val top = UiKit.hBox(context)
            top.addView(UiKit.text(context, "${o.orderCode} · ${o.customerName}", 13f, UiColors.NAVY, bold = true, mono = true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            top.addView(UiKit.badge(context, I18n.orderStatusLabel(o.status, lang), UiColors.BLUE_SOFT, UiColors.BLUE))
            c.addView(top)
            c.addView(UiKit.text(context, "${o.phone} · ${o.deliveryType.uppercase()} · ${FormatUtil.formatBDT(o.totalAmount)}", 12f, UiColors.TEXT_MUTED, mono = true))
            c.addView(UiKit.text(context, o.itemsSummary, 12f, UiColors.TEXT_SECONDARY, lang = lang))
            c.addSpace(context, 6)
            val bRow = UiKit.hBox(context)
            bRow.addView(UiKit.goldBtn(context, I18n.pick(lang, "Status", "স্ট্যাটাস")) {
                val labels = I18n.ORDER_STATUSES.map { I18n.orderStatusLabel(it, lang) }.toTypedArray()
                AlertDialog.Builder(context)
                    .setTitle(o.orderCode)
                    .setItems(labels) { _, which ->
                        db.saveOrder(o.copy(status = I18n.ORDER_STATUSES[which], updatedAtIso = FormatUtil.nowIsoTimestamp()))
                        onDataChanged()
                    }.show()
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = context.dp(6) })
            bRow.addView(UiKit.outlineBtn(context, "WhatsApp") {
                UiKit.shareWhatsApp(context, o.phone, "Asfi Telecom Order ${o.orderCode} (${I18n.orderStatusLabel(o.status, lang)}): ${o.itemsSummary} = ${FormatUtil.formatBDT(o.totalAmount)}")
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            c.addView(bRow)
            root.addView(c)
        }
    }

    private fun buildRepairs(root: LinearLayout, lang: String) {
        val fRow = UiKit.hBox(context)
        fRow.addView(UiKit.chip(context, I18n.pick(lang, "All Tickets", "সব টিকেট"), warrantyFilter == "all") { warrantyFilter = "all"; onDataChanged() })
        fRow.addHSpace(context, 8)
        fRow.addView(UiKit.chip(context, I18n.pick(lang, "Active Warranty", "সক্রিয় ওয়ারেন্টি"), warrantyFilter == "active") { warrantyFilter = "active"; onDataChanged() })
        root.addView(fRow)
        root.addSpace(context, 10)

        val all = db.getRepairs()
        val list = if (warrantyFilter == "active") {
            all.filter {
                val left = FormatUtil.getWarrantyDaysLeft(it.warrantyExpiresAt)
                it.warrantyDays > 0 && left != null && left >= 0
            }
        } else all

        if (list.isEmpty()) {
            root.addView(UiKit.emptyState(context, I18n.pick(lang, "No repair tickets found.", "কোনো সার্ভিসিং টিকেট নেই।"), lang))
            return
        }
        list.forEach { r ->
            val c = UiKit.card(context, 12)
            val top = UiKit.hBox(context)
            top.addView(UiKit.text(context, "${r.ticketCode} · ${r.deviceModel}", 13f, UiColors.NAVY, bold = true, mono = true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            top.addView(UiKit.badge(context, I18n.repairStatusLabel(r.status, lang), UiColors.GOLD_SOFT, UiColors.NAVY))
            c.addView(top)
            c.addView(UiKit.text(context, "${r.customerName} · ${r.phone} · ${I18n.serviceCategoryLabel(r.issueCategory, lang)}", 12f, UiColors.TEXT_MUTED, lang = lang))
            if (r.warrantyDays > 0 && r.warrantyExpiresAt.isNotEmpty()) {
                val daysLeft = FormatUtil.getWarrantyDaysLeft(r.warrantyExpiresAt) ?: 0
                c.addView(UiKit.text(context, "Warranty: ${r.warrantyDays}d · Until ${r.warrantyExpiresAt} ($daysLeft d left)", 11f, if (daysLeft >= 0) UiColors.EMERALD else UiColors.RED, mono = true))
            }
            c.addSpace(context, 6)
            val bRow = UiKit.hBox(context)
            bRow.addView(UiKit.goldBtn(context, I18n.pick(lang, "Update", "আপডেট")) { showRepairEditDialog(r, lang) }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = context.dp(6) })
            bRow.addView(UiKit.outlineBtn(context, "WhatsApp") { UiKit.shareWhatsApp(context, r.phone, I18n.formatRepairReceipt(lang, r)) }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            c.addView(bRow)
            root.addView(c)
        }
    }

    private fun showRepairEditDialog(r: RepairTicket, lang: String) {
        val box = UiKit.vBox(context, 14)
        var selStatus = r.status
        var selWarranty = r.warrantyDays
        val finalEt = UiKit.input(context, "0", r.finalCost.toInt().toString(), InputType.TYPE_CLASS_NUMBER, mono = true)

        box.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Status", "অবস্থা"), lang))
        val stScroll = HorizontalScrollView(context)
        val stRow = UiKit.hBox(context)
        val stViews = ArrayList<android.widget.TextView>()
        I18n.REPAIR_STATUSES.forEachIndexed { idx, st ->
            val tv = UiKit.chip(context, I18n.repairStatusLabel(st, lang), selStatus == st) {
                selStatus = st
                stViews.forEachIndexed { i, v ->
                    val a = I18n.REPAIR_STATUSES[i] == selStatus
                    v.setTextColor(if (a) UiColors.WHITE else UiColors.TEXT_SECONDARY)
                    v.setCompatBackground(roundedBg(context, if (a) UiColors.NAVY else UiColors.WHITE, if (a) UiColors.NAVY else UiColors.BORDER_STRONG, 1, 18))
                }
            }
            stViews.add(tv)
            stRow.addView(tv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { if (idx > 0) leftMargin = context.dp(6) })
        }
        stScroll.addView(stRow); box.addView(stScroll)

        box.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Warranty Days", "ওয়ারেন্টি (দিন)"), lang))
        val wRow = UiKit.hBox(context)
        val wViews = ArrayList<android.widget.TextView>()
        I18n.WARRANTY_PRESETS.forEachIndexed { idx, days ->
            val tv = UiKit.chip(context, if (days == 0) "None" else "${days}d", selWarranty == days) {
                selWarranty = days
                wViews.forEachIndexed { i, v ->
                    val a = I18n.WARRANTY_PRESETS[i] == selWarranty
                    v.setTextColor(if (a) UiColors.WHITE else UiColors.TEXT_SECONDARY)
                    v.setCompatBackground(roundedBg(context, if (a) UiColors.NAVY else UiColors.WHITE, if (a) UiColors.NAVY else UiColors.BORDER_STRONG, 1, 18))
                }
            }
            wViews.add(tv)
            wRow.addView(tv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { if (idx > 0) leftMargin = context.dp(4) })
        }
        box.addView(wRow)
        box.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Final Cost (৳)", "মোট বিল (৳)"), lang))
        box.addView(finalEt)

        AlertDialog.Builder(context)
            .setTitle("${r.ticketCode} — ${r.deviceModel}")
            .setView(box)
            .setPositiveButton(I18n.pick(lang, "Save", "সেভ")) { _, _ ->
                val expDate = FormatUtil.computeExpiryDate(FormatUtil.todayIsoDate(), selWarranty)
                db.saveRepair(r.copy(status = selStatus, finalCost = FormatUtil.clampPositive(FormatUtil.parseDouble(finalEt.text.toString())), warrantyDays = selWarranty, warrantyExpiresAt = expDate, updatedAtIso = FormatUtil.nowIsoTimestamp()))
                onDataChanged()
            }
            .setNegativeButton(I18n.pick(lang, "Cancel", "বাতিল"), null)
            .show()
    }

    private fun buildProducts(root: LinearLayout, lang: String) {
        root.addView(UiKit.goldBtn(context, I18n.pick(lang, "+ Add New Product", "+ নতুন পণ্য যোগ করুন")) { showProductDialog(null, lang) })
        root.addSpace(context, 10)
        val products = db.getProducts()
        val costs = db.getProductCostsMap()
        if (products.isEmpty()) {
            root.addView(UiKit.emptyState(context, I18n.pick(lang, "No products in inventory.", "কোনো পণ্য নেই।"), lang))
            return
        }
        products.forEach { p ->
            val c = UiKit.card(context, 10)
            val row = UiKit.hBox(context)
            val img = ImageView(context).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                setCompatBackground(roundedBg(context, UiColors.MUTED_BG, UiColors.BORDER, 1, 10))
                layoutParams = LinearLayout.LayoutParams(context.dp(50), context.dp(50)).apply { rightMargin = context.dp(10) }
            }
            ProductImageLoader.loadInto(img, p.imageUrl, 140)
            row.addView(img)
            val info = UiKit.vBox(context)
            info.addView(UiKit.text(context, if (lang == "bn") p.nameBn else p.nameEn, 13f, UiColors.TEXT_PRIMARY, bold = true, lang = lang))
            val sku = BarcodeCipher.getEffectiveProductSku(p)
            val code = BarcodeCipher.getEffectivePriceCode(p)
            info.addView(UiKit.text(context, "$sku · [$code] · Stock: ${p.stock}" + if (prefs.isOwnerMode) " · Cost: ${FormatUtil.formatBDT(costs[p.id] ?: 0.0)}" else "", 10f, if (p.stock <= 5) UiColors.ORANGE else UiColors.TEXT_MUTED, mono = true))
            row.addView(info, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(UiKit.text(context, FormatUtil.formatBDT(p.price), 14f, UiColors.NAVY, bold = true, mono = true))
            c.addView(row)
            c.addSpace(context, 6)
            val bRow = UiKit.hBox(context)
            bRow.addView(UiKit.outlineBtn(context, I18n.pick(lang, "Edit", "এডিট")) { showProductDialog(p, lang) }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = context.dp(6) })
            bRow.addView(UiKit.dangerBtn(context, I18n.pick(lang, "Delete", "মুছুন")) {
                UiKit.confirmDelete(context, lang, p.nameEn) { db.deleteProduct(p.id); onDataChanged() }
            })
            c.addView(bRow)
            root.addView(c)
        }
    }

    private fun showProductDialog(existing: Product?, lang: String) {
        val costs = db.getProductCostsMap()
        val box = UiKit.vBox(context, 14)
        val nameEnEt = UiKit.input(context, "Product Name (EN) *", existing?.nameEn ?: "")
        val nameBnEt = UiKit.input(context, "পণ্যের নাম (BN)", existing?.nameBn ?: "")
        val brandEt = UiKit.input(context, "Brand", existing?.brand ?: "")
        val descEnEt = UiKit.input(context, I18n.pick(lang, "Product Details / Description (EN)", "পণ্যের বিবরণ (EN)"), existing?.descriptionEn ?: "", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE)
        val descBnEt = UiKit.input(context, I18n.pick(lang, "Description (BN)", "পণ্যের বিবরণ (BN)"), existing?.descriptionBn ?: "", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE)
        val priceEt = UiKit.input(context, "Selling Price (৳) *", existing?.price?.toInt()?.toString() ?: "", InputType.TYPE_CLASS_NUMBER, mono = true)
        val costEt = UiKit.input(context, "Wholesale Cost (Owner Vault ৳)", (if (existing != null) costs[existing.id] ?: 0.0 else 0.0).toInt().toString(), InputType.TYPE_CLASS_NUMBER, mono = true)
        val stockEt = UiKit.input(context, "Stock Qty", existing?.stock?.toString() ?: "10", InputType.TYPE_CLASS_NUMBER, mono = true)
        var selCat = existing?.category ?: "accessories"
        var chosenImageUrl = existing?.imageUrl ?: ""

        // Photo Picker Preview
        val imgRow = UiKit.hBox(context)
        val previewImg = ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setCompatBackground(roundedBg(context, UiColors.MUTED_BG, UiColors.BORDER, 1, 10))
            layoutParams = LinearLayout.LayoutParams(context.dp(62), context.dp(62)).apply { rightMargin = context.dp(10) }
        }
        ProductImageLoader.loadInto(previewImg, chosenImageUrl, 180)
        imgRow.addView(previewImg)
        val imgBtns = UiKit.vBox(context)
        imgBtns.addView(
            UiKit.outlineBtn(context, I18n.pick(lang, "Choose Photo", "ছবি বাছুন"), minHeightDp = 40) {
                val picker = onPickImage
                if (picker == null) {
                    UiKit.toast(context, I18n.pick(lang, "Photo picker unavailable.", "ছবি বাছাই চালু নেই।"))
                    return@outlineBtn
                }
                picker { uri ->
                    if (uri != null) {
                        UiKit.toast(context, I18n.pick(lang, "Compressing photo...", "ছবি প্রস্তুত হচ্ছে..."))
                        Thread {
                            val dataUrl = ProductImageLoader.compressUriToDataUrl(context, uri)
                            Handler(Looper.getMainLooper()).post {
                                if (dataUrl != null) {
                                    chosenImageUrl = dataUrl
                                    ProductImageLoader.loadInto(previewImg, dataUrl, 180)
                                    UiKit.toast(context, I18n.pick(lang, "Photo attached!", "ছবি যুক্ত হয়েছে!"))
                                } else {
                                    UiKit.toast(context, I18n.pick(lang, "Could not compress image.", "ছবি প্রসেস করা যায়নি।"))
                                }
                            }
                        }.start()
                    }
                }
            }
        )
        imgBtns.addSpace(context, 4)
        imgBtns.addView(
            UiKit.text(context, I18n.pick(lang, "Remove Photo", "ছবি সরান"), 11f, UiColors.RED, bold = true).apply {
                isClickable = true
                setPadding(0, context.dp(4), context.dp(8), context.dp(4))
                setOnClickListener {
                    chosenImageUrl = ""
                    previewImg.setImageResource(StarterCatalog.resolveDrawableRes("key:accessories"))
                }
            }
        )
        imgRow.addView(imgBtns, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        box.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Product Photo", "পণ্যের ছবি"), lang))
        box.addView(imgRow)
        box.addSpace(context, 6)

        val catScroll = HorizontalScrollView(context)
        val catRow = UiKit.hBox(context)
        val catViews = ArrayList<android.widget.TextView>()
        I18n.PRODUCT_CATEGORIES.forEachIndexed { idx, cat ->
            val tv = UiKit.chip(context, I18n.categoryLabel(cat, lang), selCat == cat) {
                selCat = cat
                catViews.forEachIndexed { i, v ->
                    val a = I18n.PRODUCT_CATEGORIES[i] == selCat
                    v.setTextColor(if (a) UiColors.BTN_PRIMARY_FG else UiColors.TEXT_SECONDARY)
                    v.setCompatBackground(roundedBg(context, if (a) UiColors.BTN_PRIMARY_BG else UiColors.WHITE, if (a) UiColors.BTN_PRIMARY_BG else UiColors.BORDER_STRONG, 1, 18))
                }
            }
            catViews.add(tv)
            catRow.addView(tv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { if (idx > 0) leftMargin = context.dp(4) })
        }
        catScroll.addView(catRow)
        box.addView(catScroll)
        box.addView(UiKit.fieldLabel(context, "Name (EN) *", lang)); box.addView(nameEnEt)
        box.addView(UiKit.fieldLabel(context, "Name (BN)", lang)); box.addView(nameBnEt)
        box.addView(UiKit.fieldLabel(context, "Brand", lang)); box.addView(brandEt)
        box.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Details / Description (EN)", "বিবরণ (EN)"), lang)); box.addView(descEnEt)
        box.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Description (BN)", "বিবরণ (BN)"), lang)); box.addView(descBnEt)
        box.addView(UiKit.fieldLabel(context, "Sell Price (৳) *", lang)); box.addView(priceEt)
        if (prefs.isOwnerMode) { box.addView(UiKit.fieldLabel(context, "Secret Cost (৳)", lang)); box.addView(costEt) }
        box.addView(UiKit.fieldLabel(context, "Stock", lang)); box.addView(stockEt)

        val scroll = android.widget.ScrollView(context).apply { addView(box) }
        UiKit.showThemedDialog(
            context = context,
            title = if (existing == null) I18n.pick(lang, "Add Product", "নতুন পণ্য") else I18n.pick(lang, "Edit Product", "পণ্য আপডেট"),
            bodyView = scroll,
            positiveLabel = I18n.pick(lang, "Save", "সেভ"),
            negativeLabel = I18n.pick(lang, "Cancel", "বাতিল"),
            lang = lang,
            onPositive = {
                val nEn = FormatUtil.clampString(nameEnEt.text.toString(), 120)
                if (nEn.isEmpty()) { UiKit.toast(context, "Name required"); return@showThemedDialog }
                val nBn = FormatUtil.clampString(nameBnEt.text.toString(), 120).ifEmpty { nEn }
                val dEn = FormatUtil.clampString(descEnEt.text.toString(), 400)
                val dBn = FormatUtil.clampString(descBnEt.text.toString(), 400)
                val price = FormatUtil.clampPositive(FormatUtil.parseDouble(priceEt.text.toString()))
                val stock = FormatUtil.parseInt(stockEt.text.toString()).coerceAtLeast(0)
                val id = existing?.id ?: FormatUtil.generateDocId("prod")
                val sku = existing?.sku?.ifEmpty { BarcodeCipher.generateProductSku() } ?: BarcodeCipher.generateProductSku()
                val pCode = BarcodeCipher.encodePriceCode(price)
                val imgKey = when (selCat) {
                    "chargers" -> "key:fast_charger"
                    "headphones" -> "key:earphones"
                    "memory_cards" -> "key:memory_card"
                    "batteries" -> "key:battery"
                    "sim_cards" -> "key:sim_packs"
                    else -> "key:accessories"
                }
                val finalImg = chosenImageUrl.ifEmpty { imgKey }
                db.saveProduct(
                    Product(id, nEn, nBn, selCat, dEn, dBn, price, 0.0, stock, finalImg, sku, pCode, FormatUtil.clampString(brandEt.text.toString(), 60), existing?.compareAtPrice ?: 0.0, true, existing?.createdAtIso ?: FormatUtil.nowIsoTimestamp(), FormatUtil.nowIsoTimestamp())
                )
                if (prefs.isOwnerMode) {
                    db.saveProductCost(ProductCost(id, FormatUtil.clampPositive(FormatUtil.parseDouble(costEt.text.toString())), prefs.effectiveEmail()))
                }
                onDataChanged()
            }
        )
    }

    private fun buildServices(root: LinearLayout, lang: String) {
        root.addView(UiKit.goldBtn(context, I18n.pick(lang, "+ Add Repair Service", "+ নতুন সার্ভিস যোগ করুন")) {
            val box = UiKit.vBox(context, 14)
            val tEn = UiKit.input(context, "Service Title (EN) *")
            val tBn = UiKit.input(context, "শিরোনাম (BN)")
            val pr = UiKit.input(context, "Estimated Fee (৳)", "500", InputType.TYPE_CLASS_NUMBER, mono = true)
            val tr = UiKit.input(context, "Turnaround (e.g. 1 Hour)", "1 Hour")
            box.addView(tEn); box.addSpace(context, 6); box.addView(tBn); box.addSpace(context, 6); box.addView(pr); box.addSpace(context, 6); box.addView(tr)
            AlertDialog.Builder(context)
                .setTitle(I18n.pick(lang, "Add Repair Service", "নতুন সার্ভিস"))
                .setView(box)
                .setPositiveButton(I18n.pick(lang, "Save", "সেভ")) { _, _ ->
                    val name = FormatUtil.clampString(tEn.text.toString(), 120)
                    if (name.isEmpty()) return@setPositiveButton
                    db.saveService(RepairService(FormatUtil.generateDocId("srv"), name, FormatUtil.clampString(tBn.text.toString(), 120).ifEmpty { name }, "display", "", "", FormatUtil.clampPositive(FormatUtil.parseDouble(pr.text.toString())), FormatUtil.clampString(tr.text.toString(), 60), FormatUtil.clampString(tr.text.toString(), 60)))
                    onDataChanged()
                }
                .setNegativeButton(I18n.pick(lang, "Cancel", "বাতিল"), null)
                .show()
        })
        root.addSpace(context, 10)
        val services = db.getServices()
        if (services.isEmpty()) {
            root.addView(UiKit.emptyState(context, I18n.pick(lang, "No repair services added.", "কোনো সার্ভিস নেই।"), lang))
            return
        }
        services.forEach { s ->
            val c = UiKit.card(context, 12)
            val row = UiKit.hBox(context)
            val left = UiKit.vBox(context)
            left.addView(UiKit.text(context, if (lang == "bn") s.titleBn else s.titleEn, 13f, UiColors.NAVY, bold = true, lang = lang))
            left.addView(UiKit.text(context, "${I18n.serviceCategoryLabel(s.category, lang)} · ${if (lang == "bn") s.turnaroundBn else s.turnaroundEn}", 11f, UiColors.TEXT_MUTED, lang = lang))
            row.addView(left, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(UiKit.text(context, FormatUtil.formatBDT(s.estimatedPrice) + "+", 13f, UiColors.EMERALD, bold = true, mono = true))
            row.addHSpace(context, 6)
            row.addView(UiKit.dangerBtn(context, "×") {
                UiKit.confirmDelete(context, lang, s.titleEn) { db.deleteService(s.id); onDataChanged() }
            })
            c.addView(row)
            root.addView(c)
        }
    }
}
