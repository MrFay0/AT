package com.asfi.telecom.admin.ui

import android.content.Context
import android.graphics.Bitmap
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import com.asfi.telecom.admin.data.AsfiDbHelper
import com.asfi.telecom.admin.data.SessionPrefs
import com.asfi.telecom.admin.model.FormatUtil
import com.asfi.telecom.admin.model.Product
import com.asfi.telecom.admin.model.ProductCost
import com.asfi.telecom.admin.model.RestockBatch
import com.asfi.telecom.admin.model.RestockBatchItem
import com.asfi.telecom.admin.util.BarcodeCipher
import com.asfi.telecom.admin.util.I18n
import java.io.File
import java.io.FileOutputStream

class RestockBarcodesScreen(
    private val context: Context,
    private val db: AsfiDbHelper,
    private val prefs: SessionPrefs,
    private val onDataChanged: () -> Unit,
    private val onOpenScanner: () -> Unit = {}
) {
    private var subTab = "intake" // intake | cipher | sticker | history
    private var selectedProductId: String = ""
    private var draftName: String = ""
    private var draftSell: String = ""
    private var draftCost: String = "0"
    private var draftQty: String = "10"
    private var draftSku: String = BarcodeCipher.generateProductSku()
    private var matchedExistingProductId: String = ""

    fun handleScannedCode(rawCode: String) {
        val code = rawCode.trim().uppercase()
        if (code.isEmpty()) return
        subTab = "intake"
        val existing = db.getProducts().firstOrNull {
            BarcodeCipher.getEffectiveProductSku(it).equals(code, ignoreCase = true)
        }
        if (existing != null) {
            matchedExistingProductId = existing.id
            selectedProductId = existing.id
            draftName = existing.nameEn
            draftSell = existing.price.toInt().toString()
            draftCost = (db.getProductCostsMap()[existing.id] ?: 0.0).toInt().toString()
            draftSku = BarcodeCipher.getEffectiveProductSku(existing)
            UiKit.toast(context, I18n.pick(prefs.lang, "Loaded: ${existing.nameEn}", "পাওয়া গেছে: ${existing.nameBn}"))
        } else {
            matchedExistingProductId = ""
            draftSku = code
            UiKit.toast(context, I18n.pick(prefs.lang, "SKU set: $code", "SKU সেট হয়েছে: $code"))
        }
        onDataChanged()
    }

    fun build(): View {
        val lang = prefs.lang
        val root = UiKit.vBox(context, 14)

        val head = UiKit.hBox(context)
        head.addView(
            UiKit.text(context, I18n.pick(lang, "Restock & Barcodes", "রিস্টক ও বারকোড"), 19f, UiColors.NAVY, bold = true, lang = lang),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        head.addView(UiKit.goldBtn(context, I18n.pick(lang, "Scan", "স্ক্যান")) { onOpenScanner() })
        root.addView(head)
        root.addSpace(context, 10)

        val scroll = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false }
        val row = UiKit.hBox(context)
        listOf(
            "intake" to I18n.pick(lang, "Restock Intake", "রিস্টক"),
            "cipher" to I18n.pick(lang, "Price Cipher", "প্রাইস কোড"),
            "sticker" to I18n.pick(lang, "Barcode Label", "বারকোড"),
            "history" to I18n.pick(lang, "History", "ইতিহাস")
        ).forEachIndexed { idx, (id, lbl) ->
            row.addView(UiKit.chip(context, lbl, subTab == id) { subTab = id; onDataChanged() }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { if (idx > 0) leftMargin = context.dp(6) })
        }
        scroll.addView(row)
        root.addView(scroll)
        root.addSpace(context, 12)

        when (subTab) {
            "intake" -> buildIntake(root, lang)
            "cipher" -> buildCipherTool(root, lang)
            "sticker" -> buildStickerPreview(root, lang)
            "history" -> buildHistory(root, lang)
        }
        return root
    }

    private fun buildIntake(root: LinearLayout, lang: String) {
        val card = UiKit.card(context, 14)
        card.addView(UiKit.text(context, I18n.pick(lang, "Quick New Product / Restock", "নতুন পণ্য / রিস্টক যোগ"), 14f, UiColors.NAVY, bold = true, lang = lang))
        if (matchedExistingProductId.isNotEmpty()) {
            card.addSpace(context, 4)
            card.addView(UiKit.badge(context, I18n.pick(lang, "Restocking existing item (adds qty)", "বিদ্যমান পণ্যে স্টক যোগ হবে"), UiColors.EMERALD_SOFT, UiColors.EMERALD))
        }
        val nameEt = UiKit.input(context, I18n.pick(lang, "Product Name *", "পণ্যের নাম *"), draftName)
        val sellEt = UiKit.input(context, "750", draftSell, InputType.TYPE_CLASS_NUMBER, mono = true)
        val costEt = UiKit.input(context, "500", draftCost, InputType.TYPE_CLASS_NUMBER, mono = true)
        val qtyEt = UiKit.input(context, "10", draftQty, InputType.TYPE_CLASS_NUMBER, mono = true)
        val skuEt = UiKit.input(context, "AT-XXXXXX", draftSku, mono = true)
        val supplierEt = UiKit.input(context, I18n.pick(lang, "Supplier / Memo Note", "সরবরাহকারী / নোট"))
        val initialCipher = BarcodeCipher.encodePriceCode(FormatUtil.parseDouble(draftSell))
        val cipherTv = UiKit.badge(context, "Cipher: $initialCipher", UiColors.GOLD_SOFT, UiColors.NAVY, mono = true)

        sellEt.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                draftSell = s?.toString() ?: ""
                cipherTv.text = "Cipher: ${BarcodeCipher.encodePriceCode(FormatUtil.parseDouble(s?.toString()))}"
            }
            override fun afterTextChanged(s: Editable?) {}
        })
        nameEt.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { draftName = s?.toString() ?: "" }
            override fun afterTextChanged(s: Editable?) {}
        })
        costEt.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { draftCost = s?.toString() ?: "0" }
            override fun afterTextChanged(s: Editable?) {}
        })
        qtyEt.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { draftQty = s?.toString() ?: "10" }
            override fun afterTextChanged(s: Editable?) {}
        })
        skuEt.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { draftSku = s?.toString() ?: "" }
            override fun afterTextChanged(s: Editable?) {}
        })

        card.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Product Name", "পণ্যের নাম"), lang)); card.addView(nameEt)
        card.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Selling Price (৳) *", "বিক্রয়মূল্য (৳) *"), lang)); card.addView(sellEt)
        card.addSpace(context, 4); card.addView(cipherTv)
        if (prefs.isOwnerMode) {
            card.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Wholesale Cost (Owner Only ৳)", "ক্রয়মূল্য (৳)"), lang))
            card.addView(costEt)
        }
        card.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Quantity Added *", "পরিমাণ *"), lang)); card.addView(qtyEt)
        card.addView(UiKit.fieldLabel(context, "SKU / Barcode", lang))
        val skuRow = UiKit.hBox(context)
        skuRow.addView(skuEt, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = context.dp(6) })
        skuRow.addView(UiKit.outlineBtn(context, I18n.pick(lang, "Scan", "স্ক্যান")) { onOpenScanner() }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { rightMargin = context.dp(6) })
        skuRow.addView(UiKit.outlineBtn(context, I18n.pick(lang, "New", "নতুন")) {
            matchedExistingProductId = ""
            draftSku = BarcodeCipher.generateProductSku()
            skuEt.setText(draftSku)
        })
        card.addView(skuRow)
        card.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Supplier Note", "নোট"), lang)); card.addView(supplierEt)

        card.addSpace(context, 12)
        card.addView(UiKit.goldBtn(context, I18n.pick(lang, "Commit Restock Batch", "রিস্টক সেভ করুন")) {
            val cleanName = FormatUtil.clampString(nameEt.text.toString(), 120)
            val sell = FormatUtil.clampPositive(FormatUtil.parseDouble(sellEt.text.toString()))
            val cost = if (prefs.isOwnerMode) FormatUtil.clampPositive(FormatUtil.parseDouble(costEt.text.toString())) else 0.0
            val qty = FormatUtil.parseInt(qtyEt.text.toString()).coerceAtLeast(1)
            val sku = FormatUtil.clampString(skuEt.text.toString().uppercase(), 24).ifEmpty { BarcodeCipher.generateProductSku() }
            if (cleanName.isEmpty() || sell <= 0) {
                UiKit.toast(context, I18n.pick(lang, "Enter product name & selling price.", "নাম ও বিক্রয়মূল্য দিন।"))
                return@goldBtn
            }
            val code = BarcodeCipher.encodePriceCode(sell)
            val existing = if (matchedExistingProductId.isNotEmpty()) {
                db.getProducts().firstOrNull { it.id == matchedExistingProductId }
            } else {
                db.getProducts().firstOrNull { BarcodeCipher.getEffectiveProductSku(it).equals(sku, ignoreCase = true) }
            }
            val prodId: String
            if (existing != null) {
                prodId = existing.id
                db.saveProduct(
                    existing.copy(
                        nameEn = cleanName,
                        price = sell,
                        stock = existing.stock + qty,
                        sku = sku,
                        priceCode = code,
                        updatedAtIso = FormatUtil.nowIsoTimestamp()
                    )
                )
            } else {
                prodId = FormatUtil.generateDocId("prod")
                db.saveProduct(Product(prodId, cleanName, cleanName, "accessories", "", "", sell, 0.0, qty, "key:accessories", sku, code, "", 0.0, true))
            }
            if (prefs.isOwnerMode && cost > 0) {
                db.saveProductCost(ProductCost(prodId, cost, prefs.effectiveEmail()))
            }
            db.saveRestockBatch(
                RestockBatch(
                    id = FormatUtil.generateDocId("rst"),
                    batchCode = FormatUtil.generateShortCode("RST"),
                    supplierNote = FormatUtil.clampString(supplierEt.text.toString(), 200),
                    itemCount = 1,
                    totalUnits = qty,
                    totalCostAmount = cost * qty,
                    items = listOf(RestockBatchItem(prodId, sku, cleanName, qty, cost, sell, code)),
                    recordedByEmail = prefs.effectiveEmail(),
                    occurredAt = FormatUtil.todayIsoDate()
                )
            )
            selectedProductId = prodId
            matchedExistingProductId = ""
            draftName = ""
            draftSell = ""
            draftCost = "0"
            draftQty = "10"
            draftSku = BarcodeCipher.generateProductSku()
            subTab = "sticker"
            UiKit.toast(context, "Restocked $qty x $sku ($code)!")
            onDataChanged()
        })
        root.addView(card)
    }

    private fun buildCipherTool(root: LinearLayout, lang: String) {
        val encCard = UiKit.card(context, 14)
        encCard.addView(UiKit.text(context, I18n.pick(lang, "Encode Price → Cipher", "দাম → প্রাইস কোড"), 15f, UiColors.NAVY, bold = true, lang = lang))
        encCard.addView(UiKit.text(context, "Rule: A=0..490, B=500..990, C=1000..1490 · A..E=+100 · 0..9=+10", 11f, UiColors.TEXT_MUTED, mono = true))
        val priceEt = UiKit.input(context, "e.g. 750", "750", InputType.TYPE_CLASS_NUMBER, mono = true)
        val encOut = UiKit.text(context, BarcodeCipher.encodePriceCode(750.0), 32f, UiColors.NAVY, bold = true, mono = true).apply {
            gravity = Gravity.CENTER
            setCompatBackground(roundedBg(context, UiColors.GOLD_SOFT, UiColors.GOLD, 1, 10))
            setPadding(context.dp(12), context.dp(14), context.dp(12), context.dp(14))
        }
        priceEt.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                encOut.text = BarcodeCipher.encodePriceCode(FormatUtil.parseDouble(s?.toString()))
            }
            override fun afterTextChanged(s: Editable?) {}
        })
        encCard.addSpace(context, 8); encCard.addView(priceEt); encCard.addSpace(context, 8); encCard.addView(encOut)
        root.addView(encCard)

        val decCard = UiKit.card(context, 14)
        decCard.addView(UiKit.text(context, I18n.pick(lang, "Decode Cipher → Price", "প্রাইস কোড → দাম"), 15f, UiColors.NAVY, bold = true, lang = lang))
        val codeEt = UiKit.input(context, "e.g. BB5 or DB2", "BB5", mono = true)
        val decOut = UiKit.text(context, "", 14f, UiColors.EMERALD, bold = true, mono = true)
        val updateDec = { raw: String ->
            val res = BarcodeCipher.decodePriceCode(raw)
            if (res.valid) {
                decOut.text = "${FormatUtil.formatBDT(res.amount.toDouble())}\n${res.breakdown}"
                decOut.setTextColor(UiColors.EMERALD)
            } else {
                decOut.text = "Invalid cipher (use format like BB5, DB2)"
                decOut.setTextColor(UiColors.RED)
            }
        }
        updateDec("BB5")
        codeEt.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { updateDec(s?.toString() ?: "") }
            override fun afterTextChanged(s: Editable?) {}
        })
        decCard.addSpace(context, 8); decCard.addView(codeEt); decCard.addSpace(context, 8); decCard.addView(decOut)
        root.addView(decCard)
    }

    private fun buildStickerPreview(root: LinearLayout, lang: String) {
        val products = db.getProducts()
        if (products.isEmpty()) {
            root.addView(UiKit.emptyState(context, I18n.pick(lang, "Add a product first to generate barcode stickers.", "বারকোড তৈরির জন্য আগে পণ্য যোগ করুন।"), lang))
            return
        }
        val active = products.firstOrNull { it.id == selectedProductId } ?: products.first()
        selectedProductId = active.id

        val pScroll = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false }
        val pRow = UiKit.hBox(context)
        products.forEachIndexed { idx, p ->
            val short = p.nameEn.take(16)
            pRow.addView(UiKit.chip(context, short, p.id == active.id) { selectedProductId = p.id; onDataChanged() }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { if (idx > 0) leftMargin = context.dp(6) })
        }
        pScroll.addView(pRow)
        root.addView(pScroll)
        root.addSpace(context, 10)

        val sku = BarcodeCipher.getEffectiveProductSku(active)
        val code = BarcodeCipher.getEffectivePriceCode(active)
        val bmp = BarcodeCipher.renderStickerBitmap(I18n.SHOP_NAME_EN, active.nameEn, sku, code)

        val card = UiKit.card(context, 14)
        card.addView(UiKit.text(context, "Code 128B Sticker Preview", 13f, UiColors.NAVY, bold = true))
        card.addSpace(context, 8)
        card.addView(ImageView(context).apply {
            setImageBitmap(bmp)
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        })
        card.addSpace(context, 10)
        val bRow = UiKit.hBox(context)
        bRow.addView(UiKit.goldBtn(context, I18n.pick(lang, "Save PNG", "PNG সেভ")) {
            saveStickerPng(bmp, sku)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = context.dp(6) })
        bRow.addView(UiKit.outlineBtn(context, I18n.pick(lang, "Copy SKU", "SKU কপি")) {
            UiKit.copyToClipboard(context, "SKU", "$sku ($code)")
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        card.addView(bRow)
        root.addView(card)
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

    private fun buildHistory(root: LinearLayout, lang: String) {
        val batches = db.getRestockBatches()
        if (batches.isEmpty()) {
            root.addView(UiKit.emptyState(context, I18n.pick(lang, "No restock batches recorded yet.", "কোনো রিস্টক ইতিহাস নেই।"), lang))
            return
        }
        batches.forEach { b ->
            val c = UiKit.card(context, 12)
            val top = UiKit.hBox(context)
            top.addView(UiKit.text(context, b.batchCode, 14f, UiColors.NAVY, bold = true, mono = true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            top.addView(UiKit.badge(context, "${b.totalUnits} units", UiColors.EMERALD_SOFT, UiColors.EMERALD, mono = true))
            c.addView(top)
            c.addView(UiKit.text(context, "${b.occurredAt} · ${b.recordedByEmail}", 11f, UiColors.TEXT_MUTED, mono = true))
            b.items.forEach { it ->
                c.addView(UiKit.text(context, "• ${it.name} ×${it.qtyAdded} [${it.sku} / ${it.priceCode}]", 12f, UiColors.TEXT_SECONDARY, mono = true))
            }
            root.addView(c)
        }
    }
}
