package com.asfi.telecom.admin.util

import com.asfi.telecom.admin.model.CustomerDue
import com.asfi.telecom.admin.model.FormatUtil
import com.asfi.telecom.admin.model.RepairTicket

object I18n {
    const val SHOP_NAME_EN = "Asfi Telecom"
    const val SHOP_NAME_BN = "আসফি টেলিকম"
    const val SHOP_PHONE = "01774-518360"
    const val SHOP_WHATSAPP_NUMBER = "8801774518360"
    const val SHOP_ADDRESS_EN = "Adamjeenagar Koborsthan Road, Kodomtoli Noyapara, Siddhirganj, Narayanganj"
    const val SHOP_ADDRESS_BN = "আদমজীনগর কবরস্থান রোড, কদমতলী নয়াপাড়া, সিদ্ধিরগঞ্জ, নারায়ণগঞ্জ"

    fun pick(lang: String, en: String, bn: String): String = if (lang == "bn") bn else en

    fun categoryLabel(key: String, lang: String): String = when (key) {
        "chargers" -> pick(lang, "Chargers", "চার্জার")
        "batteries" -> pick(lang, "Batteries", "ব্যাটারি")
        "headphones" -> pick(lang, "Audio", "হেডফোন")
        "memory_cards" -> pick(lang, "Memory Cards", "মেমোরি কার্ড")
        "sim_cards" -> pick(lang, "SIM & MB", "মিনিট/এমবি")
        else -> pick(lang, "Accessories", "এক্সেসরিজ")
    }

    fun serviceCategoryLabel(key: String, lang: String): String = when (key) {
        "display" -> pick(lang, "Display & Touch", "ডিসপ্লে ও টাচ")
        "battery" -> pick(lang, "Battery Swap", "ব্যাটারি পরিবর্তন")
        "charging" -> pick(lang, "Charging Port & IC", "চার্জিং পোর্ট ও আইসি")
        "motherboard" -> pick(lang, "Motherboard Lab", "মাদারবোর্ড ও আইসি")
        "software" -> pick(lang, "Software & Unlock", "সফটওয়্যার ও আনলক")
        "audio" -> pick(lang, "Speaker & Mic", "স্পিকার ও মাইক")
        else -> key
    }

    fun orderStatusLabel(status: String, lang: String): String = when (status) {
        "pending" -> pick(lang, "Pending", "অপেক্ষমান")
        "confirmed" -> pick(lang, "Confirmed", "নিশ্চিত")
        "completed" -> pick(lang, "Completed", "সম্পন্ন")
        "cancelled" -> pick(lang, "Cancelled", "বাতিল")
        else -> status
    }

    fun repairStatusLabel(status: String, lang: String): String = when (status) {
        "pending" -> pick(lang, "Requested", "আবেদনকৃত")
        "diagnosing" -> pick(lang, "Diagnosing", "পরীক্ষাধীন")
        "in_progress" -> pick(lang, "In Repair", "মেরামত চলছে")
        "ready" -> pick(lang, "Ready", "প্রস্তুত")
        "completed" -> pick(lang, "Completed", "সম্পন্ন")
        "cancelled" -> pick(lang, "Cancelled", "বাতিল")
        else -> status
    }

    fun txTypeLabel(type: String, lang: String): String = when (type) {
        "sale" -> pick(lang, "Sale", "বিক্রয়")
        "repair_income" -> pick(lang, "Repair", "সার্ভিসিং")
        "due_collection" -> pick(lang, "Due Collected", "বাকি আদায়")
        "other_income" -> pick(lang, "Other Income", "অন্যান্য আয়")
        "expense" -> pick(lang, "Expense", "খরচ")
        else -> type
    }

    fun paymentMethodLabel(method: String, lang: String): String = when (method) {
        "cash" -> pick(lang, "Cash", "নগদ")
        "bkash" -> pick(lang, "bKash", "বিকাশ")
        "nagad" -> pick(lang, "Nagad", "নগদ (অ্যাপ)")
        "due" -> pick(lang, "Due (Baki)", "বাকি")
        else -> method
    }

    fun dueStatusLabel(status: String, lang: String): String = when (status) {
        "unpaid" -> pick(lang, "Unpaid", "অপরিশোধিত")
        "partial" -> pick(lang, "Partial", "আংশিক")
        "settled" -> pick(lang, "Settled", "পরিশোধিত")
        else -> status
    }

    fun operatorLabel(op: String, lang: String): String = when (op) {
        "gp" -> pick(lang, "GP", "জিপি")
        "robi" -> pick(lang, "Robi", "রবি")
        "banglalink" -> pick(lang, "Banglalink", "বাংলালিংক")
        "airtel" -> pick(lang, "Airtel", "এয়ারটেল")
        "teletalk" -> pick(lang, "Teletalk", "টেলিটক")
        else -> op
    }

    fun packTypeLabel(pack: String, lang: String): String = when (pack) {
        "flexiload" -> pick(lang, "Flexiload", "ফ্লেক্সিলোড")
        "minute" -> pick(lang, "Minute Pack", "মিনিট প্যাক")
        "mb" -> pick(lang, "MB Pack", "এমবি প্যাক")
        "drive" -> pick(lang, "Drive / Combo", "ড্রাইভ অফার")
        else -> pack
    }

    val EXPENSE_CATEGORIES = listOf(
        "parts" to ("Spare Parts" to "পার্টস ক্রয়"),
        "restock" to ("Restock" to "মালামাল ক্রয়"),
        "rent" to ("Shop Rent" to "দোকান ভাড়া"),
        "utilities" to ("Electricity/Net" to "বিদ্যুৎ/ইন্টারনেট"),
        "tools" to ("Lab Tools" to "যন্ত্রপাতি ও টুলস"),
        "misc" to ("Staff/Misc" to "অন্যান্য খরচ")
    )

    val PRODUCT_CATEGORIES = listOf("chargers", "batteries", "headphones", "memory_cards", "sim_cards", "accessories")
    val SERVICE_CATEGORIES = listOf("display", "battery", "charging", "motherboard", "software", "audio")
    val OPERATORS = listOf("gp", "robi", "banglalink", "airtel", "teletalk")
    val PACK_TYPES = listOf("flexiload", "minute", "mb", "drive")
    val WARRANTY_PRESETS = listOf(0, 7, 15, 30, 90)
    val ORDER_STATUSES = listOf("pending", "confirmed", "completed", "cancelled")
    val REPAIR_STATUSES = listOf("pending", "diagnosing", "in_progress", "ready", "completed", "cancelled")

    fun normalizeBdPhone(raw: String?): String {
        val digits = (raw ?: "").replace(Regex("\\D"), "")
        return when {
            digits.isEmpty() -> ""
            digits.startsWith("8801") && digits.length == 13 -> digits
            digits.startsWith("01") && digits.length == 11 -> "88$digits"
            digits.startsWith("1") && digits.length == 10 -> "880$digits"
            digits.length >= 10 -> digits
            else -> ""
        }
    }

    fun formatSaleReceipt(
        lang: String,
        title: String,
        totalAmount: Double,
        paidAmount: Double,
        dueAmount: Double,
        method: String,
        dateStr: String,
        customerName: String
    ): String {
        val shop = pick(lang, SHOP_NAME_EN, SHOP_NAME_BN)
        val methodText = paymentMethodLabel(method, lang)
        return if (lang == "bn") {
            buildString {
                appendLine("$shop — বিক্রয় রসিদ")
                appendLine("তারিখ: $dateStr")
                if (customerName.isNotEmpty()) appendLine("ক্রেতা: $customerName")
                appendLine("বিবরণ: $title")
                appendLine("মোট বিল: ${FormatUtil.formatBDT(totalAmount)}")
                appendLine("পরিশোধ: ${FormatUtil.formatBDT(paidAmount)} ($methodText)")
                if (dueAmount > 0) appendLine("বাকি: ${FormatUtil.formatBDT(dueAmount)}")
                append("যোগাযোগ: $SHOP_PHONE")
            }
        } else {
            buildString {
                appendLine("$shop — Sale Receipt")
                appendLine("Date: $dateStr")
                if (customerName.isNotEmpty()) appendLine("Customer: $customerName")
                appendLine("Item: $title")
                appendLine("Total: ${FormatUtil.formatBDT(totalAmount)}")
                appendLine("Paid: ${FormatUtil.formatBDT(paidAmount)} ($methodText)")
                if (dueAmount > 0) appendLine("Due: ${FormatUtil.formatBDT(dueAmount)}")
                append("Contact: $SHOP_PHONE")
            }
        }
    }

    fun formatDueReceipt(lang: String, due: CustomerDue, paidNow: Double): String {
        val shop = pick(lang, SHOP_NAME_EN, SHOP_NAME_BN)
        return if (lang == "bn") {
            buildString {
                appendLine("$shop — বাকি আদায় রসিদ")
                appendLine("ক্রেতা: ${due.customerName}")
                appendLine("বিবরণ: ${due.description}")
                appendLine("আজকে জমা: ${FormatUtil.formatBDT(paidNow)}")
                appendLine("মোট পরিশোধিত: ${FormatUtil.formatBDT(due.paidAmount)}")
                appendLine("বর্তমান বাকি: ${FormatUtil.formatBDT(due.dueAmount)}")
                append("অবস্থা: ${dueStatusLabel(due.status, lang)}")
            }
        } else {
            buildString {
                appendLine("$shop — Due Payment Receipt")
                appendLine("Customer: ${due.customerName}")
                appendLine("Item: ${due.description}")
                appendLine("Collected Now: ${FormatUtil.formatBDT(paidNow)}")
                appendLine("Total Paid: ${FormatUtil.formatBDT(due.paidAmount)}")
                appendLine("Remaining Due: ${FormatUtil.formatBDT(due.dueAmount)}")
                append("Status: ${dueStatusLabel(due.status, lang)}")
            }
        }
    }

    fun formatRepairReceipt(lang: String, repair: RepairTicket): String {
        val shop = pick(lang, SHOP_NAME_EN, SHOP_NAME_BN)
        val warrantyLine = if (repair.warrantyDays > 0 && repair.warrantyExpiresAt.isNotEmpty()) {
            pick(lang, "Warranty: ${repair.warrantyDays} days (until ${repair.warrantyExpiresAt})", "ওয়ারেন্টি: ${repair.warrantyDays} দিন (মেয়াদ ${repair.warrantyExpiresAt})")
        } else {
            pick(lang, "Warranty: None", "ওয়ারেন্টি: নেই")
        }
        return if (lang == "bn") {
            buildString {
                appendLine("$shop — সার্ভিসিং টিকেট")
                appendLine("টিকেট: ${repair.ticketCode}")
                appendLine("ক্রেতা: ${repair.customerName}")
                appendLine("মডেল: ${repair.deviceModel}")
                appendLine("সমস্যা: ${serviceCategoryLabel(repair.issueCategory, lang)}")
                appendLine("অবস্থা: ${repairStatusLabel(repair.status, lang)}")
                if (repair.finalCost > 0) appendLine("মোট বিল: ${FormatUtil.formatBDT(repair.finalCost)}")
                else appendLine("আনুমানিক: ${FormatUtil.formatBDT(repair.estimatedCost)}")
                append(warrantyLine)
            }
        } else {
            buildString {
                appendLine("$shop — Repair Ticket")
                appendLine("Ticket: ${repair.ticketCode}")
                appendLine("Customer: ${repair.customerName}")
                appendLine("Device: ${repair.deviceModel}")
                appendLine("Issue: ${serviceCategoryLabel(repair.issueCategory, lang)}")
                appendLine("Status: ${repairStatusLabel(repair.status, lang)}")
                if (repair.finalCost > 0) appendLine("Final Cost: ${FormatUtil.formatBDT(repair.finalCost)}")
                else appendLine("Est. Cost: ${FormatUtil.formatBDT(repair.estimatedCost)}")
                append(warrantyLine)
            }
        }
    }
}
