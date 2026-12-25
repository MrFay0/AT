package com.asfi.telecom.admin.ui

import android.content.Context
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import com.asfi.telecom.admin.data.AsfiDbHelper
import com.asfi.telecom.admin.data.SessionPrefs
import com.asfi.telecom.admin.model.CashClosing
import com.asfi.telecom.admin.model.FormatUtil
import com.asfi.telecom.admin.util.I18n

class CashClosingScreen(
    private val context: Context,
    private val db: AsfiDbHelper,
    private val prefs: SessionPrefs,
    private val onDataChanged: () -> Unit
) {
    private var closingDate = FormatUtil.todayIsoDate()

    fun build(): View {
        val lang = prefs.lang
        val root = UiKit.vBox(context, 14)

        val dayTx = db.getTransactions().filter { it.occurredAt == closingDate }
        val cashIn = dayTx.filter { it.type != "expense" && it.paymentMethod == "cash" }.sumOf { it.amount }
        val cashExp = dayTx.filter { it.type == "expense" && it.paymentMethod == "cash" }.sumOf { it.amount }
        val bkash = dayTx.filter { it.type != "expense" && it.paymentMethod == "bkash" }.sumOf { it.amount }
        val nagad = dayTx.filter { it.type != "expense" && it.paymentMethod == "nagad" }.sumOf { it.amount }

        root.addView(UiKit.text(context, I18n.pick(lang, "Daily Cash Closing", "দৈনিক ক্যাশ ক্লোজিং"), 19f, UiColors.NAVY, bold = true, lang = lang))
        root.addSpace(context, 8)

        val form = UiKit.card(context, 14)
        val dateRow = UiKit.hBox(context)
        val dateEt = UiKit.input(context, "YYYY-MM-DD", closingDate, mono = true)
        dateRow.addView(dateEt, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = context.dp(6) })
        dateRow.addView(UiKit.outlineBtn(context, I18n.pick(lang, "Load Day", "লোড")) {
            val d = dateEt.text.toString().trim()
            if (FormatUtil.DATE_REGEX.matches(d)) { closingDate = d; onDataChanged() }
            else UiKit.toast(context, "Use YYYY-MM-DD")
        })
        form.addView(dateRow)
        form.addSpace(context, 10)

        val sRow = UiKit.hBox(context)
        sRow.addView(UiKit.kpiCard(context, I18n.pick(lang, "Cash In (+)", "নগদ আয় (+)"), FormatUtil.formatBDT(cashIn), UiColors.EMERALD), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = context.dp(6) })
        sRow.addView(UiKit.kpiCard(context, I18n.pick(lang, "Cash Out (-)", "নগদ খরচ (-)"), FormatUtil.formatBDT(cashExp), UiColors.RED), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        form.addView(sRow)
        form.addSpace(context, 6)

        val mRow = UiKit.hBox(context)
        mRow.addView(UiKit.kpiCard(context, "bKash", FormatUtil.formatBDT(bkash), UiColors.NAVY), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = context.dp(6) })
        mRow.addView(UiKit.kpiCard(context, "Nagad", FormatUtil.formatBDT(nagad), UiColors.ORANGE), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        form.addView(mRow)
        form.addSpace(context, 8)

        form.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Opening Cash (৳)", "সকালের ক্যাশ (৳)"), lang))
        val openEt = UiKit.input(context, "0", "0", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL, mono = true)
        form.addView(openEt)

        form.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Counted Physical Cash (৳) *", "বাস্তব গণনাকৃত ক্যাশ (৳) *"), lang))
        val countEt = UiKit.input(context, "0", "", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL, mono = true)
        form.addView(countEt)

        val expectedTv = UiKit.text(context, "Expected: ${FormatUtil.formatBDT(cashIn - cashExp)}", 14f, UiColors.GOLD, bold = true, mono = true)
        val varianceTv = UiKit.text(context, "Variance: ৳0", 13f, UiColors.WHITE, bold = true, mono = true)
        val banner = UiKit.vBox(context, 12).apply {
            setCompatBackground(roundedBg(context, UiColors.NAVY, 0, 0, 10))
            addView(expectedTv)
            addView(varianceTv)
        }
        form.addSpace(context, 8)
        form.addView(banner)

        val recalc = {
            val op = FormatUtil.clampPositive(FormatUtil.parseDouble(openEt.text.toString()))
            val cnt = FormatUtil.clampPositive(FormatUtil.parseDouble(countEt.text.toString()))
            val exp = op + cashIn - cashExp
            val diff = cnt - exp
            expectedTv.text = "${I18n.pick(lang, "Expected Cash", "প্রত্যাশিত ক্যাশ")}: ${FormatUtil.formatBDT(exp)}"
            varianceTv.text = "${I18n.pick(lang, "Variance", "পার্থক্য")}: ${if (diff >= 0) "+" else ""}${FormatUtil.formatBDT(diff)}"
            varianceTv.setTextColor(if (diff == 0.0) UiColors.EMERALD_SOFT else if (diff > 0) UiColors.GOLD else UiColors.RED_SOFT)
        }
        val watcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { recalc() }
            override fun afterTextChanged(s: Editable?) {}
        }
        openEt.addTextChangedListener(watcher)
        countEt.addTextChangedListener(watcher)

        form.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Notes", "নোট"), lang))
        val notesEt = UiKit.input(context, I18n.pick(lang, "Optional closing note", "ঐচ্ছিক নোট"))
        form.addView(notesEt)

        form.addSpace(context, 10)
        form.addView(UiKit.goldBtn(context, I18n.pick(lang, "Save Cash Closing Log", "ক্লোজিং সেভ করুন")) {
            if (countEt.text.toString().trim().isEmpty()) {
                UiKit.toast(context, I18n.pick(lang, "Enter counted physical cash.", "হাতে গণনাকৃত ক্যাশ লিখুন।"))
                return@goldBtn
            }
            val op = FormatUtil.clampPositive(FormatUtil.parseDouble(openEt.text.toString()))
            val cnt = FormatUtil.clampPositive(FormatUtil.parseDouble(countEt.text.toString()))
            val exp = op + cashIn - cashExp
            val diff = cnt - exp
            db.saveCashClosing(
                CashClosing(
                    id = FormatUtil.generateDocId("cls"),
                    closingDate = closingDate,
                    openingCash = op,
                    cashInflows = cashIn,
                    cashExpenses = cashExp,
                    expectedCash = exp,
                    countedCash = cnt,
                    variance = diff,
                    bkashTotal = bkash,
                    nagadTotal = nagad,
                    notes = FormatUtil.clampString(notesEt.text.toString(), 300),
                    closedByEmail = prefs.effectiveEmail()
                )
            )
            UiKit.toast(context, I18n.pick(lang, "Closing saved!", "ক্লোজিং সংরক্ষিত!"))
            onDataChanged()
        })
        root.addView(form)

        val history = db.getCashClosings()
        root.addView(UiKit.text(context, I18n.pick(lang, "Closing History (${history.size})", "ক্লোজিং ইতিহাস (${history.size})"), 14f, UiColors.NAVY, bold = true, lang = lang))
        root.addSpace(context, 8)
        if (history.isEmpty()) {
            root.addView(UiKit.emptyState(context, I18n.pick(lang, "No cash closing audits saved yet.", "এখনো কোনো ক্লোজিং লগ নেই।"), lang))
        } else {
            history.forEach { h ->
                val c = UiKit.card(context, 12)
                val row = UiKit.hBox(context)
                val left = UiKit.vBox(context)
                left.addView(UiKit.text(context, h.closingDate, 14f, UiColors.NAVY, bold = true, mono = true))
                left.addView(UiKit.text(context, "Exp: ${FormatUtil.formatBDT(h.expectedCash)} · Counted: ${FormatUtil.formatBDT(h.countedCash)}", 11f, UiColors.TEXT_MUTED, mono = true))
                if (h.notes.isNotEmpty()) left.addView(UiKit.text(context, h.notes, 11f, UiColors.TEXT_SECONDARY, lang = lang))
                row.addView(left, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                val vColor = if (h.variance == 0.0) UiColors.EMERALD else if (h.variance > 0) UiColors.GOLD_DARK else UiColors.RED
                row.addView(UiKit.text(context, (if (h.variance >= 0) "+" else "") + FormatUtil.formatBDT(h.variance), 14f, vColor, bold = true, mono = true))
                if (prefs.isOwnerMode) {
                    row.addHSpace(context, 6)
                    row.addView(UiKit.dangerBtn(context, "×") {
                        UiKit.confirmDelete(context, lang, h.closingDate) { db.deleteCashClosing(h.id); onDataChanged() }
                    })
                }
                c.addView(row)
                root.addView(c)
            }
        }
        return root
    }
}
