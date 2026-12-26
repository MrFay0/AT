package com.asfi.telecom.admin.ui

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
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
import com.asfi.telecom.admin.util.BarcodeSheetPdf
import com.asfi.telecom.admin.util.I18n
import com.asfi.telecom.admin.util.ProductImageLoader
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors

class RestockBarcodesScreen(
    private val context: Context,
    private val db: AsfiDbHelper,
    private val prefs: SessionPrefs,
    private val onDataChanged: () -> Unit,
    private val onOpenScanner: () -> Unit = {},
    private val onPickImage: (((Uri?) -> Unit) -> Unit)? = null
) {
    private data class StagedBatchItem(
        val existingProductId: String,
        val name: String,
        val category: String,
        val brand: String,
        val descriptionEn: String,
        val imageUrl: String,
        val sellPrice: Double,
        val costPrice: Double,
        val qty: Int,
        val sku: String
    )

    private var subTab = "intake" // intake | sheet | cipher | sticker | history
    private var selectedProductId: String = ""
    private var draftName: String = ""
    private var draftBrand: String = ""
    private var draftDesc: String = ""
    private var draftCategory: String = "accessories"
    private var draftImageUrl: String = ""
    private var draftSell: String = ""
    private var draftCost: String = "0"
    private var draftQty: String = "6"
    private var draftSku: String = BarcodeCipher.generateProductSku()
    private var draftSupplierNote: String = ""
    private var matchedExistingProductId: String = ""
    private var compressingDraftImage = false
    private val pendingBatchItems = ArrayList<StagedBatchItem>()
    private val sheetQueue = LinkedHashMap<String, Int>()
    private var sheetPresetIdx = 0
    private var sheetCutLines = true
    private val mainHandler = Handler(Looper.getMainLooper())
    private val imgExec = Executors.newSingleThreadExecutor()

    fun queueAndOpenSheet(items: List<Pair<Product, Int>>, replaceExisting: Boolean = false) {
        if (replaceExisting) sheetQueue.clear()
        items.forEach { (p, qty) ->
            if (qty > 0) {
                sheetQueue[p.id] = qty.coerceAtMost(200)
            }
        }
        subTab = "sheet"
    }

    private fun defaultImageKey(cat: String): String = when (cat) {
        "chargers" -> "key:fast_charger"
        "headphones" -> "key:earphones"
        "memory_cards" -> "key:memory_card"
        "batteries" -> "key:battery"
        "sim_cards" -> "key:sim_packs"
        else -> "key:accessories"
    }

    private fun resetDraftForm() {
        matchedExistingProductId = ""
        draftName = ""
        draftBrand = ""
        draftDesc = ""
        draftImageUrl = ""
        draftSell = ""
        draftCost = "0"
        draftQty = "6"
        draftSku = BarcodeCipher.generateProductSku()
    }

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
            draftBrand = existing.brand
            draftDesc = existing.descriptionEn
            draftCategory = existing.category
            draftImageUrl = existing.imageUrl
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
        val sheetLabel = if (sheetQueue.isNotEmpty()) {
            I18n.pick(lang, "A4 PDF (${sheetQueue.values.sum()})", "A4 PDF (${sheetQueue.values.sum()})")
        } else {
            I18n.pick(lang, "A4 Sheet PDF", "A4 লেবেল PDF")
        }
        listOf(
            "intake" to I18n.pick(lang, if (pendingBatchItems.isEmpty()) "Restock Intake" else "Restock (${pendingBatchItems.size})", "রিস্টক"),
            "sheet" to sheetLabel,
            "sticker" to I18n.pick(lang, "Single Label", "একক লেবেল"),
            "cipher" to I18n.pick(lang, "Price Cipher", "প্রাইস কোড"),
            "history" to I18n.pick(lang, "History", "ইতিহাস")
        ).forEachIndexed { idx, (id, lbl) ->
            row.addView(UiKit.chip(context, lbl, subTab == id) { subTab = id; onDataChanged() }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { if (idx > 0) leftMargin = context.dp(6) })
        }
        scroll.addView(row)
        root.addView(scroll)
        root.addSpace(context, 12)

        when (subTab) {
            "intake" -> buildIntake(root, lang)
            "sheet" -> buildSheetPdfBuilder(root, lang)
            "cipher" -> buildCipherTool(root, lang)
            "sticker" -> buildStickerPreview(root, lang)
            "history" -> buildHistory(root, lang)
        }
        return root
    }

    private fun readDraftOrToast(lang: String): StagedBatchItem? {
        if (compressingDraftImage) {
            UiKit.toast(context, I18n.pick(lang, "Please wait for photo compression.", "ছবি ছোট হচ্ছে, একটু অপেক্ষা করুন।"))
            return null
        }
        val cleanName = FormatUtil.clampString(draftName, 120)
        val sell = FormatUtil.clampPositive(FormatUtil.parseDouble(draftSell))
        val cost = if (prefs.isOwnerMode) FormatUtil.clampPositive(FormatUtil.parseDouble(draftCost)) else 0.0
        val qty = FormatUtil.parseInt(draftQty).coerceAtLeast(1)
        val sku = FormatUtil.clampString(draftSku.uppercase(), 24).ifEmpty { BarcodeCipher.generateProductSku() }
        if (cleanName.isEmpty() || sell <= 0) {
            UiKit.toast(context, I18n.pick(lang, "Enter product name & selling price.", "নাম ও বিক্রয়মূল্য দিন।"))
            return null
        }
        return StagedBatchItem(
            existingProductId = matchedExistingProductId,
            name = cleanName,
            category = draftCategory,
            brand = FormatUtil.clampString(draftBrand, 60),
            descriptionEn = FormatUtil.clampString(draftDesc, 400),
            imageUrl = draftImageUrl.ifEmpty { defaultImageKey(draftCategory) },
            sellPrice = sell,
            costPrice = cost,
            qty = qty,
            sku = sku
        )
    }

    private fun commitBatchAndOpenSheet(items: List<StagedBatchItem>, lang: String) {
        if (items.isEmpty()) {
            UiKit.toast(context, I18n.pick(lang, "Add at least 1 item first.", "আগে কমপক্ষে ১টি পণ্য যোগ করুন।"))
            return
        }
        val existingProducts = db.getProducts()
        val batchItems = ArrayList<RestockBatchItem>()
        val newSheetPairs = ArrayList<Pair<Product, Int>>()
        var totalUnits = 0
        var totalCost = 0.0

        for (item in items) {
            val code = BarcodeCipher.encodePriceCode(item.sellPrice)
            val existing = if (item.existingProductId.isNotEmpty()) {
                existingProducts.firstOrNull { it.id == item.existingProductId }
            } else {
                existingProducts.firstOrNull { BarcodeCipher.getEffectiveProductSku(it).equals(item.sku, ignoreCase = true) }
            }
            val savedProd: Product = if (existing != null) {
                existing.copy(
                    nameEn = item.name,
                    nameBn = existing.nameBn.ifEmpty { item.name },
                    category = item.category,
                    brand = item.brand.ifEmpty { existing.brand },
                    descriptionEn = item.descriptionEn.ifEmpty { existing.descriptionEn },
                    imageUrl = if (item.imageUrl.startsWith("data:image/") || item.imageUrl.startsWith("http")) item.imageUrl else existing.imageUrl,
                    price = item.sellPrice,
                    stock = existing.stock + item.qty,
                    sku = item.sku,
                    priceCode = code,
                    updatedAtIso = FormatUtil.nowIsoTimestamp()
                )
            } else {
                Product(
                    id = FormatUtil.generateDocId("prod"),
                    nameEn = item.name,
                    nameBn = item.name,
                    category = item.category,
                    descriptionEn = item.descriptionEn,
                    descriptionBn = "",
                    price = item.sellPrice,
                    costPrice = 0.0,
                    stock = item.qty,
                    imageUrl = item.imageUrl,
                    sku = item.sku,
                    priceCode = code,
                    brand = item.brand,
                    compareAtPrice = 0.0,
                    active = true
                )
            }
            db.saveProduct(savedProd)
            if (prefs.isOwnerMode && item.costPrice > 0) {
                db.saveProductCost(ProductCost(savedProd.id, item.costPrice, prefs.effectiveEmail()))
            }
            batchItems.add(RestockBatchItem(savedProd.id, item.sku, item.name, item.qty, item.costPrice, item.sellPrice, code))
            newSheetPairs.add(savedProd to item.qty)
            totalUnits += item.qty
            totalCost += item.costPrice * item.qty
        }

        db.saveRestockBatch(
            RestockBatch(
                id = FormatUtil.generateDocId("rst"),
                batchCode = FormatUtil.generateShortCode("RST"),
                supplierNote = FormatUtil.clampString(draftSupplierNote, 200),
                itemCount = batchItems.size,
                totalUnits = totalUnits,
                totalCostAmount = totalCost,
                items = batchItems,
                recordedByEmail = prefs.effectiveEmail(),
                occurredAt = FormatUtil.todayIsoDate()
            )
        )

        selectedProductId = newSheetPairs.first().first.id
        pendingBatchItems.clear()
        draftSupplierNote = ""
        resetDraftForm()
        queueAndOpenSheet(newSheetPairs, replaceExisting = true)
        UiKit.toast(context, I18n.pick(lang, "Saved ${batchItems.size} item(s) · $totalUnits labels ready for A4 PDF!", "$totalUnits টি লেবেল A4 PDF এ প্রস্তুত!"))
        onDataChanged()
    }

    private fun buildIntake(root: LinearLayout, lang: String) {
        val card = UiKit.card(context, 14)
        card.addView(UiKit.text(context, I18n.pick(lang, "Add New Stock & Print A4 Barcodes", "নতুন পণ্য যোগ ও A4 বারকোড"), 14.5f, UiColors.NAVY, bold = true, lang = lang))
        card.addView(UiKit.text(context, I18n.pick(lang, "Add one or multiple items, then save all together to generate an A4 PDF barcode sheet.", "এক বা একাধিক নতুন পণ্য যোগ করে একসাথে A4 বারকোড PDF বানান।"), 11f, UiColors.TEXT_MUTED, lang = lang))
        if (matchedExistingProductId.isNotEmpty()) {
            card.addSpace(context, 6)
            card.addView(UiKit.badge(context, I18n.pick(lang, "Restocking existing item (adds qty)", "বিদ্যমান পণ্যে স্টক যোগ হবে"), UiColors.EMERALD_SOFT, UiColors.EMERALD))
        }
        card.addSpace(context, 8)

        // Photo Picker row
        val photoRow = UiKit.hBox(context).apply {
            setCompatBackground(roundedBg(context, UiColors.MUTED_BG, UiColors.BORDER, 1, 12))
            setPadding(context.dp(8), context.dp(8), context.dp(8), context.dp(8))
        }
        val previewIv = ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setCompatBackground(roundedBg(context, UiColors.WHITE, UiColors.BORDER, 1, 10))
            layoutParams = LinearLayout.LayoutParams(context.dp(54), context.dp(54)).apply { rightMargin = context.dp(10) }
            contentDescription = I18n.pick(lang, "Product Photo", "পণ্যের ছবি")
        }
        ProductImageLoader.loadInto(previewIv, draftImageUrl.ifEmpty { defaultImageKey(draftCategory) }, 180)
        photoRow.addView(previewIv)
        val photoRight = UiKit.vBox(context)
        val photoStatusTv = UiKit.text(
            context,
            when {
                draftImageUrl.startsWith("data:image/") -> I18n.pick(lang, "Custom photo attached", "ছবি যুক্ত আছে")
                draftImageUrl.startsWith("http") -> I18n.pick(lang, "Web photo attached", "ওয়েব ছবি যুক্ত আছে")
                else -> I18n.pick(lang, "Optional product photo", "ঐচ্ছিক পণ্যের ছবি")
            },
            11f, UiColors.TEXT_SECONDARY, lang = lang, maxLines = 1
        )
        photoRight.addView(photoStatusTv)
        photoRight.addSpace(context, 4)
        val photoBtnRow = UiKit.hBox(context)
        photoBtnRow.addView(UiKit.outlineBtn(context, I18n.pick(lang, "Choose Photo", "ছবি বাছুন"), minHeightDp = 38) {
            val picker = onPickImage ?: return@outlineBtn
            picker { uri ->
                if (uri == null) return@picker
                compressingDraftImage = true
                photoStatusTv.text = I18n.pick(lang, "Compressing...", "ছোট করা হচ্ছে...")
                imgExec.execute {
                    val dataUrl = ProductImageLoader.compressUriToDataUrl(context, uri)
                    mainHandler.post {
                        compressingDraftImage = false
                        if (dataUrl != null) {
                            draftImageUrl = dataUrl
                            ProductImageLoader.loadInto(previewIv, dataUrl, 180)
                            photoStatusTv.text = I18n.pick(lang, "Photo ready to sync", "ছবি প্রস্তুত")
                        } else {
                            photoStatusTv.text = I18n.pick(lang, "Image failed. Try another.", "ছবি পড়া যায়নি।")
                        }
                    }
                }
            }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { rightMargin = context.dp(6) })
        if (draftImageUrl.isNotEmpty() && !draftImageUrl.startsWith("key:")) {
            photoBtnRow.addView(UiKit.outlineBtn(context, I18n.pick(lang, "Clear", "মুছুন"), minHeightDp = 38) {
                draftImageUrl = ""
                ProductImageLoader.loadInto(previewIv, defaultImageKey(draftCategory), 180)
                photoStatusTv.text = I18n.pick(lang, "Optional product photo", "ঐচ্ছিক পণ্যের ছবি")
            })
        }
        photoRight.addView(photoBtnRow)
        photoRow.addView(photoRight, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        card.addView(photoRow)

        // Category selector chips
        card.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Category", "ক্যাটাগরি"), lang))
        val catScroll = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false }
        val catRow = UiKit.hBox(context)
        val catViews = ArrayList<android.widget.TextView>()
        I18n.PRODUCT_CATEGORIES.forEachIndexed { idx, cat ->
            val tv = UiKit.chip(context, I18n.categoryLabel(cat, lang), draftCategory == cat) {
                draftCategory = cat
                if (draftImageUrl.isEmpty() || draftImageUrl.startsWith("key:")) {
                    ProductImageLoader.loadInto(previewIv, defaultImageKey(draftCategory), 180)
                }
                catViews.forEachIndexed { i, v ->
                    val a = I18n.PRODUCT_CATEGORIES[i] == draftCategory
                    v.setTextColor(if (a) UiColors.BTN_PRIMARY_FG else UiColors.TEXT_SECONDARY)
                    v.paint.isFakeBoldText = a
                    v.setCompatBackground(roundedBg(context, if (a) UiColors.BTN_PRIMARY_BG else UiColors.WHITE, if (a) UiColors.BTN_PRIMARY_BG else UiColors.BORDER, 1, 20))
                }
            }
            catViews.add(tv)
            catRow.addView(tv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { if (idx > 0) leftMargin = context.dp(5) })
        }
        catScroll.addView(catRow)
        card.addView(catScroll)

        val nameEt = UiKit.input(context, I18n.pick(lang, "Product Name *", "পণ্যের নাম *"), draftName)
        val brandEt = UiKit.input(context, I18n.pick(lang, "Brand (optional)", "ব্র্যান্ড (ঐচ্ছিক)"), draftBrand)
        val descEt = UiKit.input(context, I18n.pick(lang, "Details / description (optional)", "পণ্যের বিবরণ (ঐচ্ছিক)"), draftDesc).apply {
            isSingleLine = false
            minLines = 2
            maxLines = 3
            gravity = Gravity.TOP or Gravity.START
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        }
        val sellEt = UiKit.input(context, "750", draftSell, InputType.TYPE_CLASS_NUMBER, mono = true)
        val costEt = UiKit.input(context, "500", draftCost, InputType.TYPE_CLASS_NUMBER, mono = true)
        val qtyEt = UiKit.input(context, "6", draftQty, InputType.TYPE_CLASS_NUMBER, mono = true)
        val skuEt = UiKit.input(context, "AT-XXXXXX", draftSku, mono = true)
        val supplierEt = UiKit.input(context, I18n.pick(lang, "Supplier / Memo Note", "সরবরাহকারী / নোট"), draftSupplierNote)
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
        brandEt.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { draftBrand = s?.toString() ?: "" }
            override fun afterTextChanged(s: Editable?) {}
        })
        descEt.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { draftDesc = s?.toString() ?: "" }
            override fun afterTextChanged(s: Editable?) {}
        })
        costEt.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { draftCost = s?.toString() ?: "0" }
            override fun afterTextChanged(s: Editable?) {}
        })
        qtyEt.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { draftQty = s?.toString() ?: "6" }
            override fun afterTextChanged(s: Editable?) {}
        })
        skuEt.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { draftSku = s?.toString() ?: "" }
            override fun afterTextChanged(s: Editable?) {}
        })
        supplierEt.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { draftSupplierNote = s?.toString() ?: "" }
            override fun afterTextChanged(s: Editable?) {}
        })

        card.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Product Name *", "পণ্যের নাম *"), lang)); card.addView(nameEt)
        card.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Brand", "ব্র্যান্ড"), lang)); card.addView(brandEt)

        val pRow = UiKit.hBox(context)
        val pCol = UiKit.vBox(context).apply {
            addView(UiKit.fieldLabel(context, I18n.pick(lang, "Selling Price (৳) *", "বিক্রয়মূল্য (৳) *"), lang))
            addView(sellEt)
        }
        val qCol = UiKit.vBox(context).apply {
            addView(UiKit.fieldLabel(context, I18n.pick(lang, "Qty / Labels *", "পরিমাণ / লেবেল *"), lang))
            addView(qtyEt)
        }
        pRow.addView(pCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = context.dp(8) })
        pRow.addView(qCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        card.addView(pRow)
        card.addSpace(context, 4); card.addView(cipherTv)

        if (prefs.isOwnerMode) {
            card.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Wholesale Cost (Owner Only ৳)", "ক্রয়মূল্য (৳)"), lang))
            card.addView(costEt)
        }

        card.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Product Details / Description", "পণ্যের বিবরণ"), lang))
        card.addView(descEt)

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

        card.addSpace(context, 12)
        val btnRow = UiKit.hBox(context)
        btnRow.addView(
            UiKit.navyBtn(context, I18n.pick(lang, "+ Add to Batch", "+ ব্যাচে যোগ করুন"), minHeightDp = 46) {
                val staged = readDraftOrToast(lang) ?: return@navyBtn
                pendingBatchItems.add(staged)
                resetDraftForm()
                UiKit.toast(context, I18n.pick(lang, "Added ${staged.name} (×${staged.qty}) to batch", "${staged.name} ব্যাচে যোগ হয়েছে"))
                onDataChanged()
            },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = context.dp(8) }
        )
        btnRow.addView(
            UiKit.goldBtn(
                context,
                if (pendingBatchItems.isEmpty()) I18n.pick(lang, "Save & A4 PDF", "সেভ ও A4 PDF") else I18n.pick(lang, "Save Batch (${pendingBatchItems.size})", "ব্যাচ সেভ (${pendingBatchItems.size})"),
                minHeightDp = 46
            ) {
                if (pendingBatchItems.isEmpty()) {
                    val staged = readDraftOrToast(lang) ?: return@goldBtn
                    commitBatchAndOpenSheet(listOf(staged), lang)
                } else {
                    val toSave = pendingBatchItems.toList()
                    commitBatchAndOpenSheet(toSave, lang)
                }
            },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        card.addView(btnRow)
        root.addView(card)

        // Pending Batch Queue Card
        if (pendingBatchItems.isNotEmpty()) {
            val totalLabels = pendingBatchItems.sumOf { it.qty }
            val bCard = UiKit.card(context, 14, UiColors.WHITE, UiColors.GOLD, 16, 12)
            val bHead = UiKit.hBox(context)
            bHead.addView(
                UiKit.text(context, I18n.pick(lang, "New Items Batch (${pendingBatchItems.size})", "নতুন পণ্যের ব্যাচ (${pendingBatchItems.size})"), 14f, UiColors.NAVY, bold = true, lang = lang),
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            )
            bHead.addView(UiKit.badge(context, "$totalLabels labels", UiColors.GOLD_SOFT, UiColors.GOLD_FG, mono = true))
            bCard.addView(bHead)
            bCard.addSpace(context, 8)

            pendingBatchItems.forEachIndexed { idx, item ->
                val row = UiKit.hBox(context).apply {
                    setCompatBackground(roundedBg(context, UiColors.MUTED_BG, UiColors.BORDER, 1, 10))
                    setPadding(context.dp(8), context.dp(8), context.dp(8), context.dp(8))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = context.dp(6)
                    }
                }
                val thumb = ImageView(context).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    setCompatBackground(roundedBg(context, UiColors.WHITE, UiColors.BORDER, 1, 8))
                    layoutParams = LinearLayout.LayoutParams(context.dp(38), context.dp(38)).apply { rightMargin = context.dp(8) }
                    contentDescription = item.name
                }
                ProductImageLoader.loadInto(thumb, item.imageUrl, 120)
                row.addView(thumb)

                val info = UiKit.vBox(context)
                info.addView(UiKit.text(context, "${item.name}  ×${item.qty}", 12.5f, UiColors.NAVY, bold = true, maxLines = 1))
                info.addView(UiKit.text(context, "${item.sku} · Code ${BarcodeCipher.encodePriceCode(item.sellPrice)} · ${FormatUtil.formatBDT(item.sellPrice)}", 10.5f, UiColors.TEXT_MUTED, mono = true, maxLines = 1))
                row.addView(info, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

                row.addView(UiKit.safeButton(context, "✕", UiColors.RED_BG, UiColors.RED, 0, minHeightDp = 40, sizeSp = 12f, radiusDp = 8) {
                    if (idx in pendingBatchItems.indices) {
                        pendingBatchItems.removeAt(idx)
                        onDataChanged()
                    }
                })
                bCard.addView(row)
            }

            bCard.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Supplier / Memo Note", "সরবরাহকারী / নোট"), lang))
            bCard.addView(supplierEt)
            bCard.addSpace(context, 10)
            bCard.addView(UiKit.goldBtn(context, I18n.pick(lang, "Save All & Build A4 Barcode PDF ($totalLabels)", "সব সেভ ও A4 PDF তৈরি ($totalLabels)")) {
                commitBatchAndOpenSheet(pendingBatchItems.toList(), lang)
            })
            root.addView(bCard)
        }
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
        val productMap = db.getProducts().associateBy { it.id }
        batches.forEach { b ->
            val c = UiKit.card(context, 12)
            val top = UiKit.hBox(context)
            top.addView(UiKit.text(context, b.batchCode, 14f, UiColors.NAVY, bold = true, mono = true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            top.addView(UiKit.badge(context, "${b.totalUnits} units", UiColors.EMERALD_SOFT, UiColors.EMERALD, mono = true))
            c.addView(top)
            c.addView(UiKit.text(context, "${b.occurredAt} · ${b.recordedByEmail}", 11f, UiColors.TEXT_MUTED, mono = true))
            if (b.supplierNote.isNotBlank()) {
                c.addView(UiKit.text(context, b.supplierNote, 11.5f, UiColors.TEXT_SECONDARY, lang = lang))
            }
            b.items.forEach { it ->
                c.addView(UiKit.text(context, "• ${it.name} ×${it.qtyAdded} [${it.sku} / ${it.priceCode}]", 12f, UiColors.TEXT_SECONDARY, mono = true))
            }
            c.addSpace(context, 8)
            c.addView(
                UiKit.goldBtn(context, I18n.pick(lang, "Print A4 Sheet (${b.totalUnits} labels)", "A4 বারকোড PDF (${b.totalUnits})"), minHeightDp = 42) {
                    val pairs = b.items.mapNotNull { item ->
                        val p = productMap[item.productId]
                            ?: productMap.values.firstOrNull { BarcodeCipher.getEffectiveProductSku(it).equals(item.sku, ignoreCase = true) }
                        if (p != null) p to item.qtyAdded.coerceAtLeast(1) else null
                    }
                    if (pairs.isEmpty()) {
                        UiKit.toast(context, I18n.pick(lang, "Products from this batch were deleted.", "এই ব্যাচের পণ্য মুছে ফেলা হয়েছে।"))
                    } else {
                        queueAndOpenSheet(pairs, replaceExisting = true)
                        onDataChanged()
                    }
                }
            )
            root.addView(c)
        }
    }

    private fun buildSheetPdfBuilder(root: LinearLayout, lang: String) {
        val products = db.getProducts()
        if (products.isEmpty()) {
            root.addView(UiKit.emptyState(context, I18n.pick(lang, "Add products first to print A4 barcode sheets.", "A4 PDF তৈরির জন্য আগে পণ্য যোগ করুন।"), lang, "pdf"))
            return
        }
        val productMap = products.associateBy { it.id }
        sheetQueue.keys.toList().forEach { if (it !in productMap) sheetQueue.remove(it) }

        val preset = BarcodeSheetPdf.PRESETS[sheetPresetIdx.coerceIn(0, BarcodeSheetPdf.PRESETS.lastIndex)]
        val totalLabels = sheetQueue.values.sum()
        val pageCount = if (totalLabels == 0) 0 else (totalLabels + preset.perPage - 1) / preset.perPage

        val summaryCard = UiKit.heroCard(context, 14, 12)
        val sRow = UiKit.hBox(context)
        val sLeft = UiKit.vBox(context)
        sLeft.addView(UiKit.text(context, I18n.pick(lang, "A4 Barcode Sheet PDF", "A4 বারকোড শিট PDF"), 15f, android.graphics.Color.WHITE, bold = true, lang = lang))
        sLeft.addView(UiKit.text(context, I18n.pick(lang, "Product Name · Code 128B · Price Code", "পণ্যের নাম · বারকোড · প্রাইস কোড"), 11f, android.graphics.Color.parseColor("#CBD5E1"), lang = lang))
        sRow.addView(sLeft, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        sRow.addView(UiKit.badge(context, "$totalLabels · ${pageCount}p", UiColors.GOLD_SOFT, UiColors.GOLD_FG, mono = true))
        summaryCard.addView(sRow)
        summaryCard.addSpace(context, 10)

        // Grid density chips (scrollable so large 2x5/2x6 presets stay comfortable to tap)
        val gScroll = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false }
        val gRow = UiKit.hBox(context)
        BarcodeSheetPdf.PRESETS.forEachIndexed { idx, pr ->
            gRow.addView(
                UiKit.chip(context, pr.label, sheetPresetIdx == idx) {
                    sheetPresetIdx = idx
                    onDataChanged()
                },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    if (idx > 0) leftMargin = context.dp(6)
                }
            )
        }
        gScroll.addView(gRow)
        summaryCard.addView(gScroll)
        summaryCard.addSpace(context, 4)
        summaryCard.addView(
            UiKit.text(
                context,
                I18n.pick(
                    lang,
                    "Tip: 2×5 & 2×6 print thicker bars — best for older cameras.",
                    "টিপস: 2×5 ও 2×6 এ মোটা বার প্রিন্ট হয় — পুরনো ক্যামেরার জন্য সেরা।"
                ),
                10.5f,
                UiColors.GOLD,
                lang = lang
            )
        )
        summaryCard.addSpace(context, 8)

        // Quick action row: + Latest Batch + Low Stock + Cut Lines + Clear
        val qScroll = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false }
        val qRow = UiKit.hBox(context)
        qRow.addView(
            UiKit.softBtn(context, I18n.pick(lang, "+ Latest Batch", "+ সর্বশেষ ব্যাচ"), UiColors.GOLD_SOFT, UiColors.GOLD_FG, minHeightDp = 40) {
                val latestBatch = db.getRestockBatches().firstOrNull()
                if (latestBatch != null && latestBatch.items.isNotEmpty()) {
                    var added = 0
                    latestBatch.items.forEach { item ->
                        val p = productMap[item.productId]
                            ?: products.firstOrNull { BarcodeCipher.getEffectiveProductSku(it).equals(item.sku, ignoreCase = true) }
                        if (p != null) {
                            sheetQueue[p.id] = item.qtyAdded.coerceIn(1, 200)
                            added++
                        }
                    }
                    if (added > 0) {
                        UiKit.toast(context, I18n.pick(lang, "Loaded $added item(s) from ${latestBatch.batchCode}", "${latestBatch.batchCode} লোড হয়েছে"))
                        onDataChanged()
                        return@softBtn
                    }
                }
                val today = FormatUtil.todayIsoDate()
                val recent = products.filter { it.updatedAtIso.startsWith(today) }
                    .ifEmpty { products.sortedByDescending { it.updatedAtIso }.take(6) }
                recent.forEach { sheetQueue[it.id] = (sheetQueue[it.id] ?: maxOf(1, minOf(6, it.stock.coerceAtLeast(1)))) }
                UiKit.toast(context, I18n.pick(lang, "Loaded ${recent.size} newest item(s)", "${recent.size}টি নতুন পণ্য লোড হয়েছে"))
                onDataChanged()
            },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { rightMargin = context.dp(6) }
        )
        qRow.addView(
            UiKit.softBtn(context, I18n.pick(lang, "+ Low Stock", "+ কম স্টক"), UiColors.NAVY_SURFACE, android.graphics.Color.WHITE, minHeightDp = 40) {
                val low = products.filter { it.stock <= 5 }
                if (low.isEmpty()) {
                    UiKit.toast(context, I18n.pick(lang, "No low-stock items.", "কম স্টকের পণ্য নেই।"))
                } else {
                    low.forEach { sheetQueue[it.id] = (sheetQueue[it.id] ?: 0) + maxOf(4, preset.cols) }
                    onDataChanged()
                }
            },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { rightMargin = context.dp(6) }
        )
        qRow.addView(
            UiKit.softBtn(
                context,
                if (sheetCutLines) I18n.pick(lang, "Cut Lines: ON", "কাট লাইন: চালু") else I18n.pick(lang, "Cut Lines: OFF", "কাট লাইন: বন্ধ"),
                if (sheetCutLines) UiColors.EMERALD_SOFT else UiColors.NAVY_SURFACE,
                if (sheetCutLines) UiColors.EMERALD else android.graphics.Color.WHITE,
                minHeightDp = 40
            ) {
                sheetCutLines = !sheetCutLines
                onDataChanged()
            },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { rightMargin = context.dp(6) }
        )
        if (sheetQueue.isNotEmpty()) {
            qRow.addView(
                UiKit.softBtn(context, I18n.pick(lang, "Clear", "মুছুন"), UiColors.RED_BG, UiColors.RED, minHeightDp = 40) {
                    sheetQueue.clear()
                    onDataChanged()
                }
            )
        }
        qScroll.addView(qRow)
        summaryCard.addView(qScroll)
        summaryCard.addSpace(context, 10)

        // Generate PDF buttons
        val genRow = UiKit.hBox(context)
        genRow.addView(
            UiKit.goldBtn(context, I18n.pick(lang, "Open / Print PDF", "PDF খুলুন / প্রিন্ট")) {
                exportSheetPdf(productMap, preset, lang, viewMode = true)
            },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = context.dp(8) }
        )
        genRow.addView(
            UiKit.outlineBtn(context, I18n.pick(lang, "Share PDF", "PDF শেয়ার")) {
                exportSheetPdf(productMap, preset, lang, viewMode = false)
            },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        summaryCard.addView(genRow)
        root.addView(summaryCard)

        // Live miniature A4 page preview
        if (totalLabels > 0) {
            val previewCard = UiKit.card(context, 12)
            previewCard.addView(UiKit.text(context, I18n.pick(lang, "Page 1 Layout Preview (${preset.cols}×${preset.rows} A4)", "পৃষ্ঠা ১ প্রিভিউ"), 12f, UiColors.NAVY, bold = true, lang = lang))
            previewCard.addSpace(context, 8)
            val filledCount = minOf(totalLabels, preset.perPage)
            previewCard.addView(A4MiniPreviewView(context, preset.cols, preset.rows, filledCount))
            root.addView(previewCard)
        }

        // Product selector list with copy steppers
        root.addView(UiKit.sectionTitle(context, I18n.pick(lang, "Choose Products & Copies", "পণ্য ও কপি সংখ্যা বাছুন"), lang))
        root.addSpace(context, 6)
        products.forEach { p ->
            val qty = sheetQueue[p.id] ?: 0
            val sku = BarcodeCipher.getEffectiveProductSku(p)
            val cipher = BarcodeCipher.getEffectivePriceCode(p)
            val c = UiKit.card(context, 11, if (qty > 0) UiColors.NAVY_SOFT else UiColors.WHITE, if (qty > 0) UiColors.GOLD else UiColors.BORDER, 13, 8)
            val row = UiKit.hBox(context)
            val left = UiKit.vBox(context)
            left.addView(UiKit.text(context, if (lang == "bn") p.nameBn.ifEmpty { p.nameEn } else p.nameEn, 13f, UiColors.NAVY, bold = true, lang = lang, maxLines = 1))
            left.addView(UiKit.text(context, "$sku · Code $cipher", 11f, UiColors.TEXT_MUTED, mono = true))
            row.addView(left, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = context.dp(8) })

            val minusBtn = UiKit.safeButton(context, "−", UiColors.MUTED_BG, UiColors.TEXT_PRIMARY, UiColors.BORDER, minHeightDp = 42, sizeSp = 15f, radiusDp = 10) {
                if (qty <= 1) sheetQueue.remove(p.id) else sheetQueue[p.id] = qty - 1
                onDataChanged()
            }
            val qtyTv = UiKit.text(context, "$qty", 14f, if (qty > 0) UiColors.NAVY else UiColors.TEXT_MUTED, bold = true, mono = true).apply {
                gravity = Gravity.CENTER
                minWidth = context.dp(30)
            }
            val plusBtn = UiKit.safeButton(context, "+", UiColors.GOLD, UiColors.GOLD_FG, 0, minHeightDp = 42, sizeSp = 15f, radiusDp = 10) {
                sheetQueue[p.id] = (qty + if (qty == 0) 6 else 1).coerceAtMost(200)
                onDataChanged()
            }
            row.addView(minusBtn, LinearLayout.LayoutParams(context.dp(42), context.dp(42)))
            row.addView(qtyTv)
            row.addView(plusBtn, LinearLayout.LayoutParams(context.dp(42), context.dp(42)))
            c.addView(row)
            root.addView(c)
        }
    }

    private fun exportSheetPdf(
        productMap: Map<String, Product>,
        preset: BarcodeSheetPdf.GridPreset,
        lang: String,
        viewMode: Boolean
    ) {
        val items = sheetQueue.mapNotNull { (id, qty) ->
            val p = productMap[id] ?: return@mapNotNull null
            if (qty > 0) BarcodeSheetPdf.SheetItem(p, qty) else null
        }
        if (items.isEmpty()) {
            UiKit.toast(context, I18n.pick(lang, "Add at least 1 product label first.", "আগে কমপক্ষে ১টি পণ্য বাছুন।"))
            return
        }
        try {
            val file = BarcodeSheetPdf.generateSheetPdf(context, items, preset, sheetCutLines, lang)
            UiKit.toast(context, I18n.pick(lang, "PDF ready (${file.length() / 1024} KB)", "PDF তৈরি হয়েছে!"))
            BarcodeSheetPdf.shareOrOpenPdf(context, file, viewMode)
        } catch (e: Exception) {
            UiKit.toast(context, "PDF error: ${e.message}")
        }
    }

    private class A4MiniPreviewView(
        context: Context,
        private val cols: Int,
        private val rows: Int,
        private val filled: Int
    ) : View(context) {
        private val sheetPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            style = android.graphics.Paint.Style.FILL
        }
        private val borderPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = UiColors.BORDER_STRONG
            style = android.graphics.Paint.Style.STROKE
            strokeWidth = 2f
        }
        private val filledPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#0B1F3A")
            style = android.graphics.Paint.Style.FILL
        }
        private val barPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#EAB308")
            style = android.graphics.Paint.Style.FILL
        }
        private val emptyPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#E2E8F0")
            style = android.graphics.Paint.Style.STROKE
            strokeWidth = 1f
        }

        override fun onMeasure(wSpec: Int, hSpec: Int) {
            val w = MeasureSpec.getSize(wSpec)
            setMeasuredDimension(w, context.dp(170))
        }

        override fun onDraw(canvas: android.graphics.Canvas) {
            val ph = (height - context.dp(12)).toFloat()
            val pw = ph * (595f / 842f)
            val left = (width - pw) / 2f
            val top = context.dp(6).toFloat()
            canvas.drawRect(left, top, left + pw, top + ph, sheetPaint)
            canvas.drawRect(left, top, left + pw, top + ph, borderPaint)

            val mx = 5f
            val my = 5f
            val gx = 2.5f
            val gy = 2f
            val cw = (pw - mx * 2f - gx * (cols - 1)) / cols
            val ch = (ph - my * 2f - gy * (rows - 1)) / rows
            for (r in 0 until rows) {
                for (c in 0 until cols) {
                    val idx = r * cols + c
                    val x = left + mx + c * (cw + gx)
                    val y = top + my + r * (ch + gy)
                    if (idx < filled) {
                        canvas.drawRect(x, y, x + cw, y + ch, filledPaint)
                        canvas.drawRect(x + 2f, y + ch - 4f, x + cw - 2f, y + ch - 1.5f, barPaint)
                    } else {
                        canvas.drawRect(x, y, x + cw, y + ch, emptyPaint)
                    }
                }
            }
        }
    }
}
