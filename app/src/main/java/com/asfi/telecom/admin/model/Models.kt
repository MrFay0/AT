package com.asfi.telecom.admin.model

import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

// Exact enums & constants synced with src/types.ts and firestore.rules

object FormatUtil {
    val PHONE_REGEX = Regex("^[0-9+\\-\\s]{6,20}$")
    val DATE_REGEX = Regex("^\\d{4}-\\d{2}-\\d{2}$")
    val EMAIL_REGEX = Regex("^[a-z0-9._%+\\-]+@[a-z0-9.\\-]+\\.[a-z]{2,}$")
    val COUPON_REGEX = Regex("^[A-Z0-9_\\-]{3,24}$")

    fun formatBDT(amount: Double): String {
        val safe = if (amount.isFinite()) amount.roundToLong() else 0L
        val fmt = NumberFormat.getIntegerInstance(Locale.US)
        return "৳${fmt.format(safe)}"
    }

    fun formatCompact(amount: Double): String {
        val safe = if (amount.isFinite()) amount.roundToLong() else 0L
        return if (kotlin.math.abs(safe) >= 100000) {
            val k = safe / 1000.0
            String.format(Locale.US, "৳%.0fk", k)
        } else {
            formatBDT(amount)
        }
    }

    fun todayIsoDate(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return sdf.format(Date())
    }

    fun futureIsoDate(daysAhead: Int): String {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, daysAhead)
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return sdf.format(cal.time)
    }

    fun futureIsoDateTime(hoursAhead: Int): String {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        cal.add(Calendar.HOUR_OF_DAY, hoursAhead)
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(cal.time)
    }

    fun nowIsoTimestamp(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date())
    }

    fun computeExpiryDate(baseIsoDate: String, warrantyDays: Int): String {
        val days = max(0, min(365, warrantyDays))
        if (days <= 0) return ""
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val cal = Calendar.getInstance()
        try {
            if (DATE_REGEX.matches(baseIsoDate)) {
                val parsed = sdf.parse(baseIsoDate)
                if (parsed != null) cal.time = parsed
            }
        } catch (_: Exception) {
        }
        cal.add(Calendar.DAY_OF_YEAR, days)
        return sdf.format(cal.time)
    }

    fun getWarrantyDaysLeft(warrantyExpiresAt: String?): Int? {
        if (warrantyExpiresAt.isNullOrEmpty() || !DATE_REGEX.matches(warrantyExpiresAt)) return null
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val today = sdf.parse(todayIsoDate()) ?: return null
            val exp = sdf.parse(warrantyExpiresAt) ?: return null
            ceil((exp.time - today.time) / (1000.0 * 60.0 * 60.0 * 24.0)).toInt()
        } catch (_: Exception) {
            null
        }
    }

    fun generateShortCode(prefix: String): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val sb = StringBuilder(prefix).append('-')
        val rnd = java.util.Random()
        for (i in 0 until 6) {
            sb.append(chars[rnd.nextInt(chars.length)])
        }
        return sb.toString()
    }

    fun generateDocId(prefix: String = "id"): String {
        val chars = "abcdefghijkmnpqrstuvwxyz0123456789"
        val sb = StringBuilder(prefix).append('_').append(System.currentTimeMillis().toString(36)).append('_')
        val rnd = java.util.Random()
        for (i in 0 until 5) {
            sb.append(chars[rnd.nextInt(chars.length)])
        }
        return sb.toString()
    }

    fun clampString(value: String?, maxLength: Int): String {
        val trimmed = (value ?: "").trim()
        return if (trimmed.length > maxLength) trimmed.substring(0, maxLength) else trimmed
    }

    fun clampPositive(value: Double, maxVal: Double = 10000000.0): Double {
        if (!value.isFinite() || value < 0.0) return 0.0
        val rounded = (value * 100.0).roundToLong() / 100.0
        return min(rounded, maxVal)
    }

    fun parseDouble(raw: String?): Double {
        return raw?.trim()?.replace(",", "")?.toDoubleOrNull() ?: 0.0
    }

    fun parseInt(raw: String?): Int {
        return raw?.trim()?.toIntOrNull() ?: 0
    }
}

data class Product(
    val id: String,
    val nameEn: String,
    val nameBn: String,
    val category: String, // chargers, batteries, headphones, memory_cards, sim_cards, accessories
    val descriptionEn: String,
    val descriptionBn: String,
    val price: Double,
    val costPrice: Double, // kept 0 on public doc; true cost stored in productCosts
    val stock: Int,
    val imageUrl: String,
    val sku: String = "",
    val priceCode: String = "",
    val brand: String = "",
    val compareAtPrice: Double = 0.0,
    val active: Boolean = true,
    val createdAtIso: String = FormatUtil.nowIsoTimestamp(),
    val updatedAtIso: String = FormatUtil.nowIsoTimestamp()
)

data class RepairService(
    val id: String,
    val titleEn: String,
    val titleBn: String,
    val category: String, // display, battery, charging, motherboard, software, audio
    val descriptionEn: String,
    val descriptionBn: String,
    val estimatedPrice: Double,
    val turnaroundEn: String,
    val turnaroundBn: String,
    val active: Boolean = true,
    val createdAtIso: String = FormatUtil.nowIsoTimestamp(),
    val updatedAtIso: String = FormatUtil.nowIsoTimestamp()
)

data class OrderItem(
    val productId: String,
    val name: String,
    val qty: Int,
    val price: Double
)

data class Order(
    val id: String,
    val orderCode: String,
    val customerUid: String,
    val customerName: String,
    val phone: String,
    val address: String,
    val deliveryType: String, // pickup, cod
    val itemsSummary: String,
    val itemCount: Int,
    val items: List<OrderItem>,
    val totalAmount: Double,
    val couponCode: String = "",
    val discountAmount: Double = 0.0,
    val notes: String = "",
    val status: String = "pending", // pending, confirmed, completed, cancelled
    val createdAtIso: String = FormatUtil.nowIsoTimestamp(),
    val updatedAtIso: String = FormatUtil.nowIsoTimestamp()
)

data class RepairTicket(
    val id: String,
    val ticketCode: String,
    val customerUid: String,
    val customerName: String,
    val phone: String,
    val deviceModel: String,
    val issueCategory: String, // display, battery, charging, motherboard, software, audio
    val issueNotes: String,
    val preferredDate: String,
    val estimatedCost: Double,
    val finalCost: Double,
    val warrantyDays: Int = 0,
    val warrantyExpiresAt: String = "",
    val status: String = "pending", // pending, diagnosing, in_progress, ready, completed, cancelled
    val createdAtIso: String = FormatUtil.nowIsoTimestamp(),
    val updatedAtIso: String = FormatUtil.nowIsoTimestamp()
)

data class Transaction(
    val id: String,
    val type: String, // sale, repair_income, due_collection, other_income, expense
    val category: String,
    val title: String,
    val amount: Double,
    val paymentMethod: String, // cash, bkash, nagad, due
    val customerName: String,
    val phone: String,
    val dueId: String,
    val notes: String,
    val occurredAt: String,
    val createdAtIso: String = FormatUtil.nowIsoTimestamp()
)

data class CustomerDue(
    val id: String,
    val customerName: String,
    val phone: String,
    val description: String,
    val totalAmount: Double,
    val paidAmount: Double,
    val dueAmount: Double,
    val status: String, // unpaid, partial, settled
    val createdAtIso: String = FormatUtil.nowIsoTimestamp(),
    val updatedAtIso: String = FormatUtil.nowIsoTimestamp()
)

data class Recharge(
    val id: String,
    val operator: String, // gp, robi, banglalink, airtel, teletalk
    val packType: String, // flexiload, minute, mb, drive
    val phone: String,
    val customerName: String,
    val amount: Double,
    val commission: Double,
    val paymentStatus: String, // paid, due
    val notes: String,
    val occurredAt: String,
    val createdAtIso: String = FormatUtil.nowIsoTimestamp()
)

data class CashClosing(
    val id: String,
    val closingDate: String,
    val openingCash: Double,
    val cashInflows: Double,
    val cashExpenses: Double,
    val expectedCash: Double,
    val countedCash: Double,
    val variance: Double,
    val bkashTotal: Double,
    val nagadTotal: Double,
    val notes: String,
    val closedByEmail: String,
    val createdAtIso: String = FormatUtil.nowIsoTimestamp()
)

data class StaffInvite(
    val id: String, // normalized email
    val email: String,
    val displayName: String,
    val role: String, // staff, admin
    val active: Boolean = true,
    val createdAtIso: String = FormatUtil.nowIsoTimestamp(),
    val updatedAtIso: String = FormatUtil.nowIsoTimestamp()
)

data class Deal(
    val id: String,
    val titleEn: String,
    val titleBn: String,
    val productId: String,
    val dealPrice: Double,
    val originalPrice: Double,
    val discountPercent: Double,
    val endsAt: String,
    val badgeTextEn: String,
    val badgeTextBn: String,
    val active: Boolean = true,
    val createdAtIso: String = FormatUtil.nowIsoTimestamp(),
    val updatedAtIso: String = FormatUtil.nowIsoTimestamp()
)

data class PromoBanner(
    val id: String,
    val titleEn: String,
    val titleBn: String,
    val subtitleEn: String,
    val subtitleBn: String,
    val ctaLabelEn: String,
    val ctaLabelBn: String,
    val targetPage: String, // shop, offers, repairs
    val accentTheme: String, // navy_gold, deal_orange, emerald
    val sortOrder: Int = 1,
    val active: Boolean = true,
    val createdAtIso: String = FormatUtil.nowIsoTimestamp(),
    val updatedAtIso: String = FormatUtil.nowIsoTimestamp()
)

data class Coupon(
    val id: String, // code
    val code: String,
    val discountType: String, // percent, flat
    val discountValue: Double,
    val minOrderAmount: Double,
    val maxDiscount: Double,
    val expiresAt: String,
    val descriptionEn: String,
    val descriptionBn: String,
    val active: Boolean = true,
    val createdAtIso: String = FormatUtil.nowIsoTimestamp(),
    val updatedAtIso: String = FormatUtil.nowIsoTimestamp()
)

data class RestockBatchItem(
    val productId: String,
    val sku: String,
    val name: String,
    val qtyAdded: Int,
    val costPrice: Double,
    val sellPrice: Double,
    val priceCode: String
)

data class RestockBatch(
    val id: String,
    val batchCode: String,
    val supplierNote: String,
    val itemCount: Int,
    val totalUnits: Int,
    val totalCostAmount: Double,
    val items: List<RestockBatchItem>,
    val recordedByEmail: String,
    val occurredAt: String,
    val createdAtIso: String = FormatUtil.nowIsoTimestamp()
)

data class ProductCost(
    val productId: String,
    val costPrice: Double,
    val lastUpdatedByEmail: String,
    val updatedAtIso: String = FormatUtil.nowIsoTimestamp()
)

data class SaleProfitLogItem(
    val productId: String,
    val sku: String,
    val name: String,
    val qty: Int,
    val unitSellPrice: Double,
    val unitCostSnapshot: Double
)

data class SaleProfitLog(
    val id: String,
    val transactionId: String,
    val occurredAt: String,
    val items: List<SaleProfitLogItem>,
    val totalSellAmount: Double,
    val recordedByRole: String, // owner, staff
    val recordedByEmail: String,
    val hasCostSnapshot: Boolean,
    val totalCostAmount: Double,
    val createdAtIso: String = FormatUtil.nowIsoTimestamp()
)

data class PendingSyncOp(
    val queueId: Long,
    val collection: String,
    val docId: String,
    val opType: String, // "upsert" or "delete"
    val payloadJson: String,
    val createdAtMs: Long
)

data class PosCartItem(
    val product: Product,
    var qty: Int,
    var unitPrice: Double
)

data class CustomerRecord(
    val id: String, // normalized e.g. cust_01712345678
    val displayName: String,
    val phone: String,
    val altPhone: String = "",
    val address: String = "",
    val notes: String = "",
    val creditLimit: Double = 0.0,
    val updatedAtIso: String = FormatUtil.nowIsoTimestamp()
)
