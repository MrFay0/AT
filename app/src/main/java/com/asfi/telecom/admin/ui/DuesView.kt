package com.asfi.telecom.admin.ui

import android.app.AlertDialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import com.asfi.telecom.admin.data.AsfiDbHelper
import com.asfi.telecom.admin.data.SessionPrefs
import com.asfi.telecom.admin.model.CustomerDue
import com.asfi.telecom.admin.model.FormatUtil
import com.asfi.telecom.admin.model.Transaction
import com.asfi.telecom.admin.util.I18n

class DuesScreen(
    private val context: Context,
    private val db: AsfiDbHelper,
    private val prefs: SessionPrefs,
    private val onDataChanged: () -> Unit
) {
    private var filterStatus = "all" // all | unpaid | partial | settled
    private var search = ""
    private var lastReceipt: Pair<String, String>? = null

    fun build(): View {
        val lang = prefs.lang
        val root = UiKit.vBox(context, 14)
        val dues = db.getDues()
        val totalOutstanding = dues.sumOf { it.dueAmount }
        val totalCollected = dues.sumOf { it.paidAmount }
        val unpaidCount = dues.count { it.status == "unpaid" }
        val partialCount = dues.count { it.status == "partial" }

        // Header + Add button
        val head = UiKit.hBox(context)
        val titleCol = UiKit.vBox(context)
        titleCol.addView(UiKit.text(context, I18n.pick(lang, "Due (Baki) Book", "বাকি খাতা"), 20f, UiColors.NAVY, bold = true, lang = lang))
        titleCol.addView(UiKit.text(context, I18n.pick(lang, "Track customer credit & payments", "ক্রেতার বাকি ও আদায়ের হিসাব"), 11.5f, UiColors.TEXT_MUTED, lang = lang))
        head.addView(titleCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        head.addView(UiKit.goldBtn(context, I18n.pick(lang, "+ Add", "+ নতুন"), minHeightDp = 44) { showAddDueDialog(lang) })
        root.addView(head)
        root.addSpace(context, 12)

        // Hero Summary Card
        val hero = UiKit.heroCard(context, 15, 12)
        val hRow = UiKit.hBox(context)
        val left = UiKit.vBox(context)
        left.addView(UiKit.text(context, I18n.pick(lang, "Total Outstanding Due", "মোট পাওনা (বাকি)"), 11.5f, Color.parseColor("#CBD5E1"), bold = true, lang = lang))
        left.addView(UiKit.text(context, FormatUtil.formatBDT(totalOutstanding), 26f, Color.parseColor("#FDBA74"), bold = true, mono = true))
        hRow.addView(left, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val right = UiKit.vBox(context).apply { gravity = Gravity.END }
        right.addView(UiKit.badge(context, "$unpaidCount Unpaid · $partialCount Partial", Color.parseColor("#1D3960"), Color.parseColor("#FDE68A")))
        right.addSpace(context, 4)
        right.addView(UiKit.text(context, "${I18n.pick(lang, "Collected", "আদায়")}: ${FormatUtil.formatCompact(totalCollected)}", 11f, Color.parseColor("#6EE7B7"), mono = true))
        hRow.addView(right)
        hero.addView(hRow)
        root.addView(hero)

        lastReceipt?.let { (phone, text) ->
            val rCard = UiKit.card(context, 12, UiColors.EMERALD_BG, UiColors.EMERALD)
            rCard.addView(UiKit.text(context, I18n.pick(lang, "Payment collected!", "বাকি আদায় সম্পন্ন!"), 13f, UiColors.EMERALD, bold = true, lang = lang))
            rCard.addSpace(context, 6)
            val bRow = UiKit.hBox(context)
            bRow.addView(UiKit.navyBtn(context, "WhatsApp", minHeightDp = 44) { UiKit.shareWhatsApp(context, phone, text) }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = context.dp(6) })
            bRow.addView(UiKit.outlineBtn(context, I18n.pick(lang, "Copy", "কপি"), minHeightDp = 44) { UiKit.copyToClipboard(context, "Due Receipt", text) }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = context.dp(6) })
            bRow.addView(UiKit.outlineBtn(context, "×", minHeightDp = 44) { lastReceipt = null; onDataChanged() })
            rCard.addView(bRow)
            root.addView(rCard)
        }

        // Status filter chips
        val fRow = UiKit.hBox(context)
        listOf(
            "all" to I18n.pick(lang, "All", "সব"),
            "unpaid" to I18n.pick(lang, "Unpaid", "বাকি"),
            "partial" to I18n.pick(lang, "Partial", "আংশিক"),
            "settled" to I18n.pick(lang, "Settled", "পরিশোধ")
        ).forEachIndexed { idx, (id, lbl) ->
            fRow.addView(
                UiKit.chip(context, lbl, filterStatus == id) { filterStatus = id; onDataChanged() },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { if (idx > 0) leftMargin = context.dp(6) }
            )
        }
        root.addView(fRow)
        root.addSpace(context, 10)

        // Search
        val sCard = UiKit.card(context, 10, UiColors.WHITE, UiColors.BORDER, 14, 10)
        val searchEt = UiKit.input(context, I18n.pick(lang, "Search customer name or phone...", "নাম বা ফোন দিয়ে খুঁজুন..."), search).apply {
            setCompatBackground(roundedBg(context, UiColors.MUTED_BG, 0, 0, 10))
        }
        val sRow = UiKit.hBox(context)
        sRow.addView(searchEt, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = context.dp(6) })
        sRow.addView(UiKit.navyBtn(context, I18n.pick(lang, "Go", "খুঁজুন"), minHeightDp = 48) { search = searchEt.text.toString(); onDataChanged() })
        sCard.addView(sRow)
        root.addView(sCard)

        val q = search.trim().lowercase()
        val filtered = dues
            .filter { filterStatus == "all" || it.status == filterStatus }
            .filter { q.isEmpty() || it.customerName.lowercase().contains(q) || it.phone.lowercase().contains(q) || it.description.lowercase().contains(q) }

        if (filtered.isEmpty()) {
            root.addView(UiKit.emptyState(context, I18n.pick(lang, "No due accounts found.", "কোনো বাকি হিসাব নেই।"), lang, "wallet"))
        } else {
            filtered.forEach { d ->
                val c = UiKit.card(context, 13, bottomMarginDp = 10)
                val top = UiKit.hBox(context)
                val left = UiKit.vBox(context)
                left.addView(UiKit.text(context, d.customerName, 14.5f, UiColors.NAVY, bold = true, lang = lang))
                left.addView(UiKit.text(context, d.phone, 11.5f, UiColors.TEXT_MUTED, mono = true))
                top.addView(left, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                val (bg, fg) = when (d.status) {
                    "settled" -> UiColors.EMERALD_BG to UiColors.EMERALD
                    "partial" -> UiColors.BLUE_SOFT to UiColors.BLUE
                    else -> UiColors.RED_BG to UiColors.RED
                }
                top.addView(UiKit.badge(context, I18n.dueStatusLabel(d.status, lang), bg, fg))
                c.addView(top)
                c.addSpace(context, 5)
                c.addView(UiKit.text(context, d.description, 12.5f, UiColors.TEXT_SECONDARY, lang = lang))
                c.addSpace(context, 8)
                c.addView(repayProgressBar(d.paidAmount, d.totalAmount))
                c.addSpace(context, 6)
                val stats = UiKit.hBox(context)
                stats.addView(UiKit.text(context, "Paid ${FormatUtil.formatBDT(d.paidAmount)} / ${FormatUtil.formatBDT(d.totalAmount)}", 11f, UiColors.TEXT_MUTED, mono = true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                stats.addView(UiKit.text(context, FormatUtil.formatBDT(d.dueAmount), 16f, if (d.dueAmount > 0) UiColors.RED else UiColors.EMERALD, bold = true, mono = true))
                c.addView(stats)
                c.addSpace(context, 8)
                val btns = UiKit.hBox(context)
                if (d.dueAmount > 0) {
                    btns.addView(UiKit.goldBtn(context, I18n.pick(lang, "Collect", "আদায়"), minHeightDp = 44) { showCollectDialog(d, lang) }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = context.dp(6) })
                }
                btns.addView(UiKit.outlineBtn(context, "WhatsApp", minHeightDp = 44) {
                    UiKit.shareWhatsApp(context, d.phone, I18n.formatDueReceipt(lang, d, 0.0))
                }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = context.dp(6) })
                btns.addView(UiKit.dangerBtn(context, "×") {
                    UiKit.confirmDelete(context, lang, d.customerName) { db.deleteDue(d.id); onDataChanged() }
                })
                c.addView(btns)
                root.addView(c)
            }
        }
        return root
    }

    private fun repayProgressBar(paid: Double, total: Double): View {
        val ratio = if (total > 0) (paid / total).toFloat().coerceIn(0f, 1f) else 0f
        return object : View(context) {
            private val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = UiColors.MUTED_BG }
            private val fg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (ratio >= 1f) UiColors.EMERALD else UiColors.BLUE }
            override fun onMeasure(wSpec: Int, hSpec: Int) { setMeasuredDimension(MeasureSpec.getSize(wSpec), context.dp(6)) }
            override fun onDraw(canvas: Canvas) {
                val r = height / 2f
                canvas.drawRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), r, r, bg)
                if (ratio > 0f) {
                    canvas.drawRoundRect(RectF(0f, 0f, (width * ratio).coerceAtLeast(height.toFloat()), height.toFloat()), r, r, fg)
                }
            }
        }
    }

    private fun showAddDueDialog(lang: String) {
        val box = UiKit.vBox(context, 16)
        val nameEt = UiKit.input(context, I18n.pick(lang, "Customer Name *", "ক্রেতার নাম *"))
        val phoneEt = UiKit.input(context, "017XXXXXXXX", "", InputType.TYPE_CLASS_PHONE, mono = true)
        val descEt = UiKit.input(context, I18n.pick(lang, "Item / Service Description *", "বিবরণ *"))
        val totalEt = UiKit.input(context, "0", "", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL, mono = true)
        val paidEt = UiKit.input(context, "0", "0", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL, mono = true)
        box.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Customer Name", "ক্রেতার নাম"), lang)); box.addView(nameEt)
        box.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Mobile Number", "মোবাইল নম্বর"), lang)); box.addView(phoneEt)
        box.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Description", "বিবরণ"), lang)); box.addView(descEt)
        box.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Total Amount (৳)", "মোট টাকা (৳)"), lang)); box.addView(totalEt)
        box.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Paid Now (৳)", "জমা (৳)"), lang)); box.addView(paidEt)

        AlertDialog.Builder(context)
            .setTitle(I18n.pick(lang, "Add Customer Due", "নতুন বাকি হিসাব"))
            .setView(android.widget.ScrollView(context).apply { addView(box) })
            .setPositiveButton(I18n.pick(lang, "Save", "সেভ")) { _, _ ->
                val name = FormatUtil.clampString(nameEt.text.toString(), 100)
                val phone = FormatUtil.clampString(phoneEt.text.toString(), 20)
                val desc = FormatUtil.clampString(descEt.text.toString(), 200)
                val total = FormatUtil.clampPositive(FormatUtil.parseDouble(totalEt.text.toString()))
                val paid = FormatUtil.clampPositive(FormatUtil.parseDouble(paidEt.text.toString()), total)
                val due = (total - paid).coerceAtLeast(0.0)
                if (name.isEmpty() || desc.isEmpty() || !FormatUtil.PHONE_REGEX.matches(phone) || total <= 0) {
                    UiKit.toast(context, I18n.pick(lang, "Enter valid name, phone, description & amount.", "সঠিক নাম, ফোন, বিবরণ ও টাকা দিন।"))
                    return@setPositiveButton
                }
                val status = if (due == 0.0) "settled" else if (paid > 0) "partial" else "unpaid"
                db.saveDue(CustomerDue(FormatUtil.generateDocId("due"), name, phone, desc, total, paid, due, status))
                onDataChanged()
            }
            .setNegativeButton(I18n.pick(lang, "Cancel", "বাতিল"), null)
            .show()
    }

    private fun showCollectDialog(due: CustomerDue, lang: String) {
        val box = UiKit.vBox(context, 16)
        box.addView(UiKit.text(context, "${due.customerName} — ${I18n.pick(lang, "Due", "বাকি")}: ${FormatUtil.formatBDT(due.dueAmount)}", 13f, UiColors.NAVY, bold = true))
        val amtEt = UiKit.input(context, due.dueAmount.toInt().toString(), due.dueAmount.toInt().toString(), InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL, mono = true)
        box.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Amount to Collect (৳)", "জমার পরিমাণ (৳)"), lang))
        box.addView(amtEt)
        var chosenMethod = "cash"
        val mRow = UiKit.hBox(context)
        val buttons = ArrayList<android.widget.TextView>()
        val ids = listOf("cash" to "Cash", "bkash" to "bKash", "nagad" to "Nagad")
        ids.forEachIndexed { idx, (id, lbl) ->
            val tv = UiKit.chip(context, lbl, chosenMethod == id) {
                chosenMethod = id
                buttons.forEachIndexed { i, b ->
                    val act = ids[i].first == chosenMethod
                    b.setTextColor(if (act) UiColors.BTN_PRIMARY_FG else UiColors.TEXT_SECONDARY)
                    b.setCompatBackground(roundedBg(context, if (act) UiColors.BTN_PRIMARY_BG else UiColors.WHITE, if (act) UiColors.BTN_PRIMARY_BG else UiColors.BORDER, 1, 20))
                }
            }
            buttons.add(tv)
            mRow.addView(tv, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { if (idx > 0) leftMargin = context.dp(6) })
        }
        box.addSpace(context, 8)
        box.addView(mRow)

        AlertDialog.Builder(context)
            .setTitle(I18n.pick(lang, "Collect Payment", "বাকি আদায়"))
            .setView(box)
            .setPositiveButton(I18n.pick(lang, "Confirm", "নিশ্চিত")) { _, _ ->
                val pay = FormatUtil.clampPositive(FormatUtil.parseDouble(amtEt.text.toString()))
                if (pay <= 0 || pay > due.dueAmount) {
                    UiKit.toast(context, I18n.pick(lang, "Invalid amount.", "সঠিক পরিমাণ লিখুন।"))
                    return@setPositiveButton
                }
                val newPaid = FormatUtil.clampPositive(due.paidAmount + pay, due.totalAmount)
                val newDue = (due.totalAmount - newPaid).coerceAtLeast(0.0)
                val status = if (newDue == 0.0) "settled" else "partial"
                val updated = due.copy(paidAmount = newPaid, dueAmount = newDue, status = status, updatedAtIso = FormatUtil.nowIsoTimestamp())
                db.saveDue(updated)
                db.saveTransaction(
                    Transaction(
                        FormatUtil.generateDocId("tx"), "due_collection", "due_collection",
                        FormatUtil.clampString("${I18n.pick(lang, "Due Collection", "বাকি আদায়")}: ${due.customerName}", 140),
                        pay, chosenMethod, due.customerName, due.phone, due.id, due.description.take(300), FormatUtil.todayIsoDate()
                    )
                )
                lastReceipt = due.phone to I18n.formatDueReceipt(lang, updated, pay)
                onDataChanged()
            }
            .setNegativeButton(I18n.pick(lang, "Cancel", "বাতিল"), null)
            .show()
    }
}
