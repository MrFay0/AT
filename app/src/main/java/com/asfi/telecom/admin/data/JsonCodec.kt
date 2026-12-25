package com.asfi.telecom.admin.data

import com.asfi.telecom.admin.model.CashClosing
import com.asfi.telecom.admin.model.Coupon
import com.asfi.telecom.admin.model.CustomerDue
import com.asfi.telecom.admin.model.CustomerRecord
import com.asfi.telecom.admin.model.Deal
import com.asfi.telecom.admin.model.FormatUtil
import com.asfi.telecom.admin.model.Order
import com.asfi.telecom.admin.model.OrderItem
import com.asfi.telecom.admin.model.Product
import com.asfi.telecom.admin.model.ProductCost
import com.asfi.telecom.admin.model.PromoBanner
import com.asfi.telecom.admin.model.Recharge
import com.asfi.telecom.admin.model.RepairService
import com.asfi.telecom.admin.model.RepairTicket
import com.asfi.telecom.admin.model.RestockBatch
import com.asfi.telecom.admin.model.RestockBatchItem
import com.asfi.telecom.admin.model.SaleProfitLog
import com.asfi.telecom.admin.model.SaleProfitLogItem
import com.asfi.telecom.admin.model.StaffInvite
import com.asfi.telecom.admin.model.Transaction
import org.json.JSONArray
import org.json.JSONObject

object JsonCodec {
    fun productToJson(p: Product): JSONObject = JSONObject().apply {
        put("id", p.id)
        put("nameEn", p.nameEn)
        put("nameBn", p.nameBn)
        put("category", p.category)
        put("descriptionEn", p.descriptionEn)
        put("descriptionBn", p.descriptionBn)
        put("price", p.price)
        put("costPrice", p.costPrice)
        put("stock", p.stock)
        put("imageUrl", p.imageUrl)
        put("sku", p.sku)
        put("priceCode", p.priceCode)
        put("brand", p.brand)
        put("compareAtPrice", p.compareAtPrice)
        put("active", p.active)
        put("createdAt", p.createdAtIso)
        put("updatedAt", p.updatedAtIso)
    }

    fun productFromJson(j: JSONObject, idFallback: String = ""): Product = Product(
        id = j.optString("id", idFallback),
        nameEn = j.optString("nameEn", ""),
        nameBn = j.optString("nameBn", ""),
        category = j.optString("category", "accessories"),
        descriptionEn = j.optString("descriptionEn", ""),
        descriptionBn = j.optString("descriptionBn", ""),
        price = j.optDouble("price", 0.0),
        costPrice = j.optDouble("costPrice", 0.0),
        stock = j.optInt("stock", 0),
        imageUrl = j.optString("imageUrl", "key:accessories"),
        sku = j.optString("sku", ""),
        priceCode = j.optString("priceCode", ""),
        brand = j.optString("brand", ""),
        compareAtPrice = j.optDouble("compareAtPrice", 0.0),
        active = j.optBoolean("active", true),
        createdAtIso = j.optString("createdAt", FormatUtil.nowIsoTimestamp()),
        updatedAtIso = j.optString("updatedAt", FormatUtil.nowIsoTimestamp())
    )

    fun serviceToJson(s: RepairService): JSONObject = JSONObject().apply {
        put("id", s.id)
        put("titleEn", s.titleEn)
        put("titleBn", s.titleBn)
        put("category", s.category)
        put("descriptionEn", s.descriptionEn)
        put("descriptionBn", s.descriptionBn)
        put("estimatedPrice", s.estimatedPrice)
        put("turnaroundEn", s.turnaroundEn)
        put("turnaroundBn", s.turnaroundBn)
        put("active", s.active)
        put("createdAt", s.createdAtIso)
        put("updatedAt", s.updatedAtIso)
    }

    fun serviceFromJson(j: JSONObject, idFallback: String = ""): RepairService = RepairService(
        id = j.optString("id", idFallback),
        titleEn = j.optString("titleEn", ""),
        titleBn = j.optString("titleBn", ""),
        category = j.optString("category", "display"),
        descriptionEn = j.optString("descriptionEn", ""),
        descriptionBn = j.optString("descriptionBn", ""),
        estimatedPrice = j.optDouble("estimatedPrice", 0.0),
        turnaroundEn = j.optString("turnaroundEn", ""),
        turnaroundBn = j.optString("turnaroundBn", ""),
        active = j.optBoolean("active", true),
        createdAtIso = j.optString("createdAt", FormatUtil.nowIsoTimestamp()),
        updatedAtIso = j.optString("updatedAt", FormatUtil.nowIsoTimestamp())
    )

    fun orderToJson(o: Order): JSONObject = JSONObject().apply {
        put("id", o.id)
        put("orderCode", o.orderCode)
        put("customerUid", o.customerUid)
        put("customerName", o.customerName)
        put("phone", o.phone)
        put("address", o.address)
        put("deliveryType", o.deliveryType)
        put("itemsSummary", o.itemsSummary)
        put("itemCount", o.itemCount)
        val arr = JSONArray()
        for (it in o.items) {
            arr.put(JSONObject().apply {
                put("productId", it.productId)
                put("name", it.name)
                put("qty", it.qty)
                put("price", it.price)
            })
        }
        put("items", arr)
        put("totalAmount", o.totalAmount)
        put("couponCode", o.couponCode)
        put("discountAmount", o.discountAmount)
        put("notes", o.notes)
        put("status", o.status)
        put("createdAt", o.createdAtIso)
        put("updatedAt", o.updatedAtIso)
    }

    fun orderFromJson(j: JSONObject, idFallback: String = ""): Order {
        val items = ArrayList<OrderItem>()
        val arr = j.optJSONArray("items")
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val it = arr.optJSONObject(i) ?: continue
                items.add(OrderItem(it.optString("productId"), it.optString("name"), it.optInt("qty", 1), it.optDouble("price", 0.0)))
            }
        }
        return Order(
            id = j.optString("id", idFallback),
            orderCode = j.optString("orderCode", ""),
            customerUid = j.optString("customerUid", ""),
            customerName = j.optString("customerName", ""),
            phone = j.optString("phone", ""),
            address = j.optString("address", ""),
            deliveryType = j.optString("deliveryType", "pickup"),
            itemsSummary = j.optString("itemsSummary", ""),
            itemCount = j.optInt("itemCount", items.sumOf { it.qty }.coerceAtLeast(1)),
            items = items,
            totalAmount = j.optDouble("totalAmount", 0.0),
            couponCode = j.optString("couponCode", ""),
            discountAmount = j.optDouble("discountAmount", 0.0),
            notes = j.optString("notes", ""),
            status = j.optString("status", "pending"),
            createdAtIso = j.optString("createdAt", FormatUtil.nowIsoTimestamp()),
            updatedAtIso = j.optString("updatedAt", FormatUtil.nowIsoTimestamp())
        )
    }

    fun repairToJson(r: RepairTicket): JSONObject = JSONObject().apply {
        put("id", r.id)
        put("ticketCode", r.ticketCode)
        put("customerUid", r.customerUid)
        put("customerName", r.customerName)
        put("phone", r.phone)
        put("deviceModel", r.deviceModel)
        put("issueCategory", r.issueCategory)
        put("issueNotes", r.issueNotes)
        put("preferredDate", r.preferredDate)
        put("estimatedCost", r.estimatedCost)
        put("finalCost", r.finalCost)
        put("warrantyDays", r.warrantyDays)
        put("warrantyExpiresAt", r.warrantyExpiresAt)
        put("status", r.status)
        put("createdAt", r.createdAtIso)
        put("updatedAt", r.updatedAtIso)
    }

    fun repairFromJson(j: JSONObject, idFallback: String = ""): RepairTicket = RepairTicket(
        id = j.optString("id", idFallback),
        ticketCode = j.optString("ticketCode", ""),
        customerUid = j.optString("customerUid", ""),
        customerName = j.optString("customerName", ""),
        phone = j.optString("phone", ""),
        deviceModel = j.optString("deviceModel", ""),
        issueCategory = j.optString("issueCategory", "display"),
        issueNotes = j.optString("issueNotes", ""),
        preferredDate = j.optString("preferredDate", FormatUtil.todayIsoDate()),
        estimatedCost = j.optDouble("estimatedCost", 0.0),
        finalCost = j.optDouble("finalCost", 0.0),
        warrantyDays = j.optInt("warrantyDays", 0),
        warrantyExpiresAt = j.optString("warrantyExpiresAt", ""),
        status = j.optString("status", "pending"),
        createdAtIso = j.optString("createdAt", FormatUtil.nowIsoTimestamp()),
        updatedAtIso = j.optString("updatedAt", FormatUtil.nowIsoTimestamp())
    )

    fun txToJson(t: Transaction): JSONObject = JSONObject().apply {
        put("id", t.id)
        put("type", t.type)
        put("category", t.category)
        put("title", t.title)
        put("amount", t.amount)
        put("paymentMethod", t.paymentMethod)
        put("customerName", t.customerName)
        put("phone", t.phone)
        put("dueId", t.dueId)
        put("notes", t.notes)
        put("occurredAt", t.occurredAt)
        put("createdAt", t.createdAtIso)
    }

    fun txFromJson(j: JSONObject, idFallback: String = ""): Transaction = Transaction(
        id = j.optString("id", idFallback),
        type = j.optString("type", "sale"),
        category = j.optString("category", ""),
        title = j.optString("title", ""),
        amount = j.optDouble("amount", 0.0),
        paymentMethod = j.optString("paymentMethod", "cash"),
        customerName = j.optString("customerName", ""),
        phone = j.optString("phone", ""),
        dueId = j.optString("dueId", ""),
        notes = j.optString("notes", ""),
        occurredAt = j.optString("occurredAt", FormatUtil.todayIsoDate()),
        createdAtIso = j.optString("createdAt", FormatUtil.nowIsoTimestamp())
    )

    fun dueToJson(d: CustomerDue): JSONObject = JSONObject().apply {
        put("id", d.id)
        put("customerName", d.customerName)
        put("phone", d.phone)
        put("description", d.description)
        put("totalAmount", d.totalAmount)
        put("paidAmount", d.paidAmount)
        put("dueAmount", d.dueAmount)
        put("status", d.status)
        put("createdAt", d.createdAtIso)
        put("updatedAt", d.updatedAtIso)
    }

    fun dueFromJson(j: JSONObject, idFallback: String = ""): CustomerDue = CustomerDue(
        id = j.optString("id", idFallback),
        customerName = j.optString("customerName", ""),
        phone = j.optString("phone", ""),
        description = j.optString("description", ""),
        totalAmount = j.optDouble("totalAmount", 0.0),
        paidAmount = j.optDouble("paidAmount", 0.0),
        dueAmount = j.optDouble("dueAmount", 0.0),
        status = j.optString("status", "unpaid"),
        createdAtIso = j.optString("createdAt", FormatUtil.nowIsoTimestamp()),
        updatedAtIso = j.optString("updatedAt", FormatUtil.nowIsoTimestamp())
    )

    fun rechargeToJson(r: Recharge): JSONObject = JSONObject().apply {
        put("id", r.id)
        put("operator", r.operator)
        put("packType", r.packType)
        put("phone", r.phone)
        put("customerName", r.customerName)
        put("amount", r.amount)
        put("commission", r.commission)
        put("paymentStatus", r.paymentStatus)
        put("notes", r.notes)
        put("occurredAt", r.occurredAt)
        put("createdAt", r.createdAtIso)
    }

    fun rechargeFromJson(j: JSONObject, idFallback: String = ""): Recharge = Recharge(
        id = j.optString("id", idFallback),
        operator = j.optString("operator", "gp"),
        packType = j.optString("packType", "flexiload"),
        phone = j.optString("phone", ""),
        customerName = j.optString("customerName", ""),
        amount = j.optDouble("amount", 0.0),
        commission = j.optDouble("commission", 0.0),
        paymentStatus = j.optString("paymentStatus", "paid"),
        notes = j.optString("notes", ""),
        occurredAt = j.optString("occurredAt", FormatUtil.todayIsoDate()),
        createdAtIso = j.optString("createdAt", FormatUtil.nowIsoTimestamp())
    )

    fun closingToJson(c: CashClosing): JSONObject = JSONObject().apply {
        put("id", c.id)
        put("closingDate", c.closingDate)
        put("openingCash", c.openingCash)
        put("cashInflows", c.cashInflows)
        put("cashExpenses", c.cashExpenses)
        put("expectedCash", c.expectedCash)
        put("countedCash", c.countedCash)
        put("variance", c.variance)
        put("bkashTotal", c.bkashTotal)
        put("nagadTotal", c.nagadTotal)
        put("notes", c.notes)
        put("closedByEmail", c.closedByEmail)
        put("createdAt", c.createdAtIso)
    }

    fun closingFromJson(j: JSONObject, idFallback: String = ""): CashClosing = CashClosing(
        id = j.optString("id", idFallback),
        closingDate = j.optString("closingDate", FormatUtil.todayIsoDate()),
        openingCash = j.optDouble("openingCash", 0.0),
        cashInflows = j.optDouble("cashInflows", 0.0),
        cashExpenses = j.optDouble("cashExpenses", 0.0),
        expectedCash = j.optDouble("expectedCash", 0.0),
        countedCash = j.optDouble("countedCash", 0.0),
        variance = j.optDouble("variance", 0.0),
        bkashTotal = j.optDouble("bkashTotal", 0.0),
        nagadTotal = j.optDouble("nagadTotal", 0.0),
        notes = j.optString("notes", ""),
        closedByEmail = j.optString("closedByEmail", ""),
        createdAtIso = j.optString("createdAt", FormatUtil.nowIsoTimestamp())
    )

    fun staffToJson(s: StaffInvite): JSONObject = JSONObject().apply {
        put("id", s.id)
        put("email", s.email)
        put("displayName", s.displayName)
        put("role", s.role)
        put("active", s.active)
        put("createdAt", s.createdAtIso)
        put("updatedAt", s.updatedAtIso)
    }

    fun staffFromJson(j: JSONObject, idFallback: String = ""): StaffInvite = StaffInvite(
        id = j.optString("id", idFallback),
        email = j.optString("email", idFallback),
        displayName = j.optString("displayName", ""),
        role = j.optString("role", "staff"),
        active = j.optBoolean("active", true),
        createdAtIso = j.optString("createdAt", FormatUtil.nowIsoTimestamp()),
        updatedAtIso = j.optString("updatedAt", FormatUtil.nowIsoTimestamp())
    )

    fun dealToJson(d: Deal): JSONObject = JSONObject().apply {
        put("id", d.id)
        put("titleEn", d.titleEn)
        put("titleBn", d.titleBn)
        put("productId", d.productId)
        put("dealPrice", d.dealPrice)
        put("originalPrice", d.originalPrice)
        put("discountPercent", d.discountPercent)
        put("endsAt", d.endsAt)
        put("badgeTextEn", d.badgeTextEn)
        put("badgeTextBn", d.badgeTextBn)
        put("active", d.active)
        put("createdAt", d.createdAtIso)
        put("updatedAt", d.updatedAtIso)
    }

    fun dealFromJson(j: JSONObject, idFallback: String = ""): Deal = Deal(
        id = j.optString("id", idFallback),
        titleEn = j.optString("titleEn", ""),
        titleBn = j.optString("titleBn", ""),
        productId = j.optString("productId", ""),
        dealPrice = j.optDouble("dealPrice", 0.0),
        originalPrice = j.optDouble("originalPrice", 0.0),
        discountPercent = j.optDouble("discountPercent", 0.0),
        endsAt = j.optString("endsAt", FormatUtil.futureIsoDateTime(48)),
        badgeTextEn = j.optString("badgeTextEn", "FLASH DEAL"),
        badgeTextBn = j.optString("badgeTextBn", "ফ্ল্যাশ ডিল"),
        active = j.optBoolean("active", true),
        createdAtIso = j.optString("createdAt", FormatUtil.nowIsoTimestamp()),
        updatedAtIso = j.optString("updatedAt", FormatUtil.nowIsoTimestamp())
    )

    fun bannerToJson(b: PromoBanner): JSONObject = JSONObject().apply {
        put("id", b.id)
        put("titleEn", b.titleEn)
        put("titleBn", b.titleBn)
        put("subtitleEn", b.subtitleEn)
        put("subtitleBn", b.subtitleBn)
        put("ctaLabelEn", b.ctaLabelEn)
        put("ctaLabelBn", b.ctaLabelBn)
        put("targetPage", b.targetPage)
        put("accentTheme", b.accentTheme)
        put("sortOrder", b.sortOrder)
        put("active", b.active)
        put("createdAt", b.createdAtIso)
        put("updatedAt", b.updatedAtIso)
    }

    fun bannerFromJson(j: JSONObject, idFallback: String = ""): PromoBanner = PromoBanner(
        id = j.optString("id", idFallback),
        titleEn = j.optString("titleEn", ""),
        titleBn = j.optString("titleBn", ""),
        subtitleEn = j.optString("subtitleEn", ""),
        subtitleBn = j.optString("subtitleBn", ""),
        ctaLabelEn = j.optString("ctaLabelEn", "Shop Now"),
        ctaLabelBn = j.optString("ctaLabelBn", "কিনুন"),
        targetPage = j.optString("targetPage", "offers"),
        accentTheme = j.optString("accentTheme", "navy_gold"),
        sortOrder = j.optInt("sortOrder", 1),
        active = j.optBoolean("active", true),
        createdAtIso = j.optString("createdAt", FormatUtil.nowIsoTimestamp()),
        updatedAtIso = j.optString("updatedAt", FormatUtil.nowIsoTimestamp())
    )

    fun couponToJson(c: Coupon): JSONObject = JSONObject().apply {
        put("id", c.id)
        put("code", c.code)
        put("discountType", c.discountType)
        put("discountValue", c.discountValue)
        put("minOrderAmount", c.minOrderAmount)
        put("maxDiscount", c.maxDiscount)
        put("expiresAt", c.expiresAt)
        put("descriptionEn", c.descriptionEn)
        put("descriptionBn", c.descriptionBn)
        put("active", c.active)
        put("createdAt", c.createdAtIso)
        put("updatedAt", c.updatedAtIso)
    }

    fun couponFromJson(j: JSONObject, idFallback: String = ""): Coupon = Coupon(
        id = j.optString("id", idFallback),
        code = j.optString("code", idFallback),
        discountType = j.optString("discountType", "percent"),
        discountValue = j.optDouble("discountValue", 0.0),
        minOrderAmount = j.optDouble("minOrderAmount", 0.0),
        maxDiscount = j.optDouble("maxDiscount", 0.0),
        expiresAt = j.optString("expiresAt", FormatUtil.futureIsoDate(30)),
        descriptionEn = j.optString("descriptionEn", ""),
        descriptionBn = j.optString("descriptionBn", ""),
        active = j.optBoolean("active", true),
        createdAtIso = j.optString("createdAt", FormatUtil.nowIsoTimestamp()),
        updatedAtIso = j.optString("updatedAt", FormatUtil.nowIsoTimestamp())
    )

    fun restockToJson(r: RestockBatch): JSONObject = JSONObject().apply {
        put("id", r.id)
        put("batchCode", r.batchCode)
        put("supplierNote", r.supplierNote)
        put("itemCount", r.itemCount)
        put("totalUnits", r.totalUnits)
        put("totalCostAmount", r.totalCostAmount)
        val arr = JSONArray()
        for (it in r.items) {
            arr.put(JSONObject().apply {
                put("productId", it.productId)
                put("sku", it.sku)
                put("name", it.name)
                put("qtyAdded", it.qtyAdded)
                put("costPrice", it.costPrice)
                put("sellPrice", it.sellPrice)
                put("priceCode", it.priceCode)
            })
        }
        put("items", arr)
        put("recordedByEmail", r.recordedByEmail)
        put("occurredAt", r.occurredAt)
        put("createdAt", r.createdAtIso)
    }

    fun restockFromJson(j: JSONObject, idFallback: String = ""): RestockBatch {
        val items = ArrayList<RestockBatchItem>()
        val arr = j.optJSONArray("items")
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val it = arr.optJSONObject(i) ?: continue
                items.add(
                    RestockBatchItem(
                        productId = it.optString("productId"),
                        sku = it.optString("sku"),
                        name = it.optString("name"),
                        qtyAdded = it.optInt("qtyAdded", 0),
                        costPrice = it.optDouble("costPrice", 0.0),
                        sellPrice = it.optDouble("sellPrice", 0.0),
                        priceCode = it.optString("priceCode")
                    )
                )
            }
        }
        return RestockBatch(
            id = j.optString("id", idFallback),
            batchCode = j.optString("batchCode", ""),
            supplierNote = j.optString("supplierNote", ""),
            itemCount = j.optInt("itemCount", items.size),
            totalUnits = j.optInt("totalUnits", items.sumOf { it.qtyAdded }),
            totalCostAmount = j.optDouble("totalCostAmount", 0.0),
            items = items,
            recordedByEmail = j.optString("recordedByEmail", ""),
            occurredAt = j.optString("occurredAt", FormatUtil.todayIsoDate()),
            createdAtIso = j.optString("createdAt", FormatUtil.nowIsoTimestamp())
        )
    }

    fun productCostToJson(c: ProductCost): JSONObject = JSONObject().apply {
        put("productId", c.productId)
        put("costPrice", c.costPrice)
        put("lastUpdatedByEmail", c.lastUpdatedByEmail)
        put("updatedAt", c.updatedAtIso)
    }

    fun productCostFromJson(j: JSONObject, idFallback: String = ""): ProductCost = ProductCost(
        productId = j.optString("productId", idFallback),
        costPrice = j.optDouble("costPrice", 0.0),
        lastUpdatedByEmail = j.optString("lastUpdatedByEmail", ""),
        updatedAtIso = j.optString("updatedAt", FormatUtil.nowIsoTimestamp())
    )

    fun profitLogToJson(l: SaleProfitLog): JSONObject = JSONObject().apply {
        put("id", l.id)
        put("transactionId", l.transactionId)
        put("occurredAt", l.occurredAt)
        val arr = JSONArray()
        for (it in l.items) {
            arr.put(JSONObject().apply {
                put("productId", it.productId)
                put("sku", it.sku)
                put("name", it.name)
                put("qty", it.qty)
                put("unitSellPrice", it.unitSellPrice)
                put("unitCostSnapshot", it.unitCostSnapshot)
            })
        }
        put("items", arr)
        put("totalSellAmount", l.totalSellAmount)
        put("recordedByRole", l.recordedByRole)
        put("recordedByEmail", l.recordedByEmail)
        put("hasCostSnapshot", l.hasCostSnapshot)
        put("totalCostAmount", l.totalCostAmount)
        put("createdAt", l.createdAtIso)
    }

    fun profitLogFromJson(j: JSONObject, idFallback: String = ""): SaleProfitLog {
        val items = ArrayList<SaleProfitLogItem>()
        val arr = j.optJSONArray("items")
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val it = arr.optJSONObject(i) ?: continue
                items.add(
                    SaleProfitLogItem(
                        productId = it.optString("productId"),
                        sku = it.optString("sku"),
                        name = it.optString("name"),
                        qty = it.optInt("qty", 1),
                        unitSellPrice = it.optDouble("unitSellPrice", 0.0),
                        unitCostSnapshot = it.optDouble("unitCostSnapshot", -1.0)
                    )
                )
            }
        }
        return SaleProfitLog(
            id = j.optString("id", idFallback),
            transactionId = j.optString("transactionId", ""),
            occurredAt = j.optString("occurredAt", FormatUtil.todayIsoDate()),
            items = items,
            totalSellAmount = j.optDouble("totalSellAmount", 0.0),
            recordedByRole = j.optString("recordedByRole", "owner"),
            recordedByEmail = j.optString("recordedByEmail", ""),
            hasCostSnapshot = j.optBoolean("hasCostSnapshot", true),
            totalCostAmount = j.optDouble("totalCostAmount", 0.0),
            createdAtIso = j.optString("createdAt", FormatUtil.nowIsoTimestamp())
        )
    }

    // ---- Firestore REST API v1 typed field encoding/decoding ----

    fun firestoreFieldsToJson(fields: JSONObject): JSONObject {
        val out = JSONObject()
        val keys = fields.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val v = fields.optJSONObject(k) ?: continue
            out.put(k, decodeFirestoreValue(v))
        }
        return out
    }

    private fun decodeFirestoreValue(v: JSONObject): Any? {
        return when {
            v.has("stringValue") -> v.optString("stringValue", "")
            v.has("doubleValue") -> v.optDouble("doubleValue", 0.0)
            v.has("integerValue") -> v.optString("integerValue", "0").toDoubleOrNull() ?: 0.0
            v.has("booleanValue") -> v.optBoolean("booleanValue", false)
            v.has("timestampValue") -> v.optString("timestampValue", "")
            v.has("arrayValue") -> {
                val arrObj = v.optJSONObject("arrayValue")
                val vals = arrObj?.optJSONArray("values") ?: JSONArray()
                val outArr = JSONArray()
                for (i in 0 until vals.length()) {
                    val elem = vals.optJSONObject(i) ?: continue
                    outArr.put(decodeFirestoreValue(elem))
                }
                outArr
            }
            v.has("mapValue") -> {
                val mf = v.optJSONObject("mapValue")?.optJSONObject("fields") ?: JSONObject()
                firestoreFieldsToJson(mf)
            }
            else -> JSONObject.NULL
        }
    }

    fun jsonToFirestoreFields(obj: JSONObject, serverTimestampFields: Set<String> = emptySet(), omitKeys: Set<String> = setOf("id")): JSONObject {
        val fields = JSONObject()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            if (k in omitKeys || k in serverTimestampFields) continue
            val value = obj.opt(k) ?: continue
            if (value === JSONObject.NULL) continue
            fields.put(k, encodeFirestoreValue(value))
        }
        return fields
    }

    private fun encodeFirestoreValue(value: Any?): JSONObject {
        return when (value) {
            is Boolean -> JSONObject().put("booleanValue", value)
            is Int -> JSONObject().put("integerValue", value.toString())
            is Long -> JSONObject().put("integerValue", value.toString())
            is Double -> {
                if (value % 1.0 == 0.0) JSONObject().put("integerValue", value.toLong().toString())
                else JSONObject().put("doubleValue", value)
            }
            is Float -> JSONObject().put("doubleValue", value.toDouble())
            is String -> JSONObject().put("stringValue", value)
            is JSONArray -> {
                val arr = JSONArray()
                for (i in 0 until value.length()) {
                    arr.put(encodeFirestoreValue(value.opt(i)))
                }
                JSONObject().put("arrayValue", JSONObject().put("values", arr))
            }
            is JSONObject -> {
                val fields = JSONObject()
                val keys = value.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    fields.put(k, encodeFirestoreValue(value.opt(k)))
                }
                JSONObject().put("mapValue", JSONObject().put("fields", fields))
            }
            else -> JSONObject().put("stringValue", value.toString())
        }
    }

    fun customerToJson(c: CustomerRecord): JSONObject = JSONObject().apply {
        put("id", c.id)
        put("displayName", c.displayName)
        put("phone", c.phone)
        put("altPhone", c.altPhone)
        put("address", c.address)
        put("notes", c.notes)
        put("creditLimit", c.creditLimit)
        put("updatedAt", c.updatedAtIso)
    }

    fun customerFromJson(j: JSONObject, idFallback: String = ""): CustomerRecord = CustomerRecord(
        id = j.optString("id", idFallback),
        displayName = j.optString("displayName", ""),
        phone = j.optString("phone", ""),
        altPhone = j.optString("altPhone", ""),
        address = j.optString("address", ""),
        notes = j.optString("notes", ""),
        creditLimit = j.optDouble("creditLimit", 0.0),
        updatedAtIso = j.optString("updatedAt", FormatUtil.nowIsoTimestamp())
    )
}
