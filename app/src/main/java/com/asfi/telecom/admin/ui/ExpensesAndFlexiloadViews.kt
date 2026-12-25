package com.asfi.telecom.admin.ui

import android.content.Context
import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import com.asfi.telecom.admin.data.AsfiDbHelper
import com.asfi.telecom.admin.data.SessionPrefs
import com.asfi.telecom.admin.model.CustomerDue
import com.asfi.telecom.admin.model.FormatUtil
import com.asfi.telecom.admin.model.Recharge
import com.asfi.telecom.admin.model.Transaction
import com.asfi.telecom.admin.util.I18n

class ExpensesScreen(
    private val context: Context,
    private val db: AsfiDbHelper,
    private val prefs: SessionPrefs,
    private val onDataChanged: () -> Unit
) {
    private var selectedCat = I18n.EXPENSE_CATEGORIES.first().first
    private var method = "cash"

    fun build(): View {
        val lang = prefs.lang
        val root = UiKit.vBox(context, 14)
        val expenses = db.getTransactions().filter { it.type == "expense" }
        val total = expenses.sumOf { it.amount }

        root.addView(UiKit.text(context, I18n.pick(lang, "Shop Expenses", "খরচের হিসাব"), 19f, UiColors.NAVY, bold = true, lang = lang))
        root.addSpace(context, 8)
        root.addView(UiKit.kpiCard(context, I18n.pick(lang, "Total Expenses", "মোট খরচ"), FormatUtil.formatBDT(total), UiColors.RED, UiColors.RED_SOFT, UiColors.RED, UiColors.RED))
        root.addSpace(context, 8)

        val form = UiKit.card(context, 14)
        form.addView(UiKit.text(context, I18n.pick(lang, "Log Shop Expense", "দোকানের খরচ লিখুন"), 14f, UiColors.NAVY, bold = true, lang = lang))
        form.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Category", "খরচের খাত"), lang))
        val catScroll = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false }
        val catRow = UiKit.hBox(context)
        I18n.EXPENSE_CATEGORIES.forEachIndexed { idx, (key, pair) ->
            catRow.addView(UiKit.chip(context, I18n.pick(lang, pair.first, pair.second), selectedCat == key) { selectedCat = key; onDataChanged() }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { if (idx > 0) leftMargin = context.dp(6) })
        }
        catScroll.addView(catRow)
        form.addView(catScroll)

        form.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Description *", "বিবরণ *"), lang))
        val titleEt = UiKit.input(context, I18n.pick(lang, "e.g. Display glue & charging ribbon", "যেমন: ডিসপ্লে গ্লু"))
        form.addView(titleEt)

        form.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Amount (৳) *", "টাকার পরিমাণ (৳) *"), lang))
        val amtEt = UiKit.input(context, "0", "", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL, mono = true)
        form.addView(amtEt)

        form.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Date (YYYY-MM-DD)", "তারিখ"), lang))
        val dateEt = UiKit.input(context, FormatUtil.todayIsoDate(), FormatUtil.todayIsoDate(), mono = true)
        form.addView(dateEt)

        form.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Payment Method", "পেমেন্ট মাধ্যম"), lang))
        val mRow = UiKit.hBox(context)
        listOf("cash" to I18n.pick(lang, "Cash", "নগদ"), "bkash" to "bKash", "nagad" to "Nagad").forEachIndexed { idx, (id, lbl) ->
            mRow.addView(UiKit.chip(context, lbl, method == id) { method = id; onDataChanged() }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { if (idx > 0) leftMargin = context.dp(6) })
        }
        form.addView(mRow)

        form.addSpace(context, 10)
        form.addView(UiKit.navyBtn(context, I18n.pick(lang, "Save Expense", "খরচ সেভ করুন")) {
            val cleanTitle = FormatUtil.clampString(titleEt.text.toString(), 140)
            val amt = FormatUtil.clampPositive(FormatUtil.parseDouble(amtEt.text.toString()))
            val dt = FormatUtil.clampString(dateEt.text.toString(), 20)
            if (cleanTitle.isEmpty() || amt <= 0 || !FormatUtil.DATE_REGEX.matches(dt)) {
                UiKit.toast(context, I18n.pick(lang, "Enter valid description, amount & date.", "সঠিক বিবরণ, টাকা ও তারিখ দিন।"))
                return@navyBtn
            }
            db.saveTransaction(
                Transaction(
                    id = FormatUtil.generateDocId("exp"),
                    type = "expense",
                    category = selectedCat,
                    title = cleanTitle,
                    amount = amt,
                    paymentMethod = method,
                    customerName = "",
                    phone = "",
                    dueId = "",
                    notes = "",
                    occurredAt = dt
                )
            )
            UiKit.toast(context, I18n.pick(lang, "Expense saved!", "খরচ সেভ হয়েছে!"))
            onDataChanged()
        })
        root.addView(form)

        root.addView(UiKit.text(context, I18n.pick(lang, "Expense History (${expenses.size})", "খরচের তালিকা (${expenses.size})"), 14f, UiColors.NAVY, bold = true, lang = lang))
        root.addSpace(context, 8)
        if (expenses.isEmpty()) {
            root.addView(UiKit.emptyState(context, I18n.pick(lang, "No expenses logged yet.", "কোনো খরচ লেখা হয়নি।"), lang))
        } else {
            expenses.take(40).forEach { tx ->
                val c = UiKit.card(context, 12)
                val row = UiKit.hBox(context)
                val left = UiKit.vBox(context)
                left.addView(UiKit.text(context, tx.title, 13f, UiColors.TEXT_PRIMARY, bold = true, lang = lang))
                left.addView(UiKit.text(context, "${tx.occurredAt} · ${tx.category} · ${I18n.paymentMethodLabel(tx.paymentMethod, lang)}", 11f, UiColors.TEXT_MUTED, lang = lang))
                row.addView(left, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                row.addView(UiKit.text(context, "-" + FormatUtil.formatBDT(tx.amount), 14f, UiColors.RED, bold = true, mono = true))
                row.addHSpace(context, 6)
                row.addView(UiKit.dangerBtn(context, "×") {
                    UiKit.confirmDelete(context, lang, tx.title) { db.deleteTransaction(tx.id); onDataChanged() }
                })
                c.addView(row)
                root.addView(c)
            }
        }
        return root
    }
}

class FlexiloadScreen(
    private val context: Context,
    private val db: AsfiDbHelper,
    private val prefs: SessionPrefs,
    private val onDataChanged: () -> Unit
) {
    private var operator = "gp"
    private var packType = "flexiload"
    private var payStatus = "paid"
    private var filterOp = "all"

    fun build(): View {
        val lang = prefs.lang
        val root = UiKit.vBox(context, 14)
        val recharges = db.getRecharges()
        val today = FormatUtil.todayIsoDate()
        val todayVol = recharges.filter { it.occurredAt == today }.sumOf { it.amount }
        val totalComm = recharges.sumOf { it.commission }
        val unpaid = recharges.filter { it.paymentStatus == "due" }.sumOf { it.amount }

        root.addView(UiKit.text(context, I18n.pick(lang, "Flexiload & Offers", "ফ্লেক্সিলোড ও অফার"), 19f, UiColors.NAVY, bold = true, lang = lang))
        root.addSpace(context, 8)

        val kRow = UiKit.hBox(context)
        kRow.addView(UiKit.kpiCard(context, I18n.pick(lang, "Today", "আজকে"), FormatUtil.formatBDT(todayVol), UiColors.NAVY), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = context.dp(6) })
        kRow.addView(UiKit.kpiCard(context, I18n.pick(lang, "Commission", "কমিশন"), FormatUtil.formatBDT(totalComm), UiColors.EMERALD), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = context.dp(6) })
        kRow.addView(UiKit.kpiCard(context, I18n.pick(lang, "Unpaid", "বাকি"), FormatUtil.formatBDT(unpaid), UiColors.ORANGE), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(kRow)
        root.addSpace(context, 10)

        val form = UiKit.card(context, 14)
        val opScroll = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false }
        val opRow = UiKit.hBox(context)
        I18n.OPERATORS.forEachIndexed { idx, op ->
            opRow.addView(UiKit.chip(context, I18n.operatorLabel(op, lang), operator == op) { operator = op; onDataChanged() }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { if (idx > 0) leftMargin = context.dp(6) })
        }
        opScroll.addView(opRow)
        form.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Operator", "অপারেটর"), lang))
        form.addView(opScroll)

        val packScroll = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false }
        val packRow = UiKit.hBox(context)
        I18n.PACK_TYPES.forEachIndexed { idx, pk ->
            packRow.addView(UiKit.chip(context, I18n.packTypeLabel(pk, lang), packType == pk) { packType = pk; onDataChanged() }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { if (idx > 0) leftMargin = context.dp(6) })
        }
        packScroll.addView(packRow)
        form.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Pack Type", "প্যাকের ধরন"), lang))
        form.addView(packScroll)

        val phoneEt = UiKit.input(context, "017XXXXXXXX", "", InputType.TYPE_CLASS_PHONE, mono = true)
        val custEt = UiKit.input(context, I18n.pick(lang, "Customer Name (for due)", "ক্রেতার নাম"))
        val amtEt = UiKit.input(context, "100", "", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL, mono = true)
        val commEt = UiKit.input(context, "0", "0", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL, mono = true)
        val syncCb = CheckBox(context).apply { text = I18n.pick(lang, "Also record in Ledger / Due Book", "আয়/বাকি খাতায় যোগ করুন"); isChecked = true; setTextColor(UiColors.TEXT_PRIMARY) }

        form.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Mobile Number *", "মোবাইল নম্বর *"), lang)); form.addView(phoneEt)
        form.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Amount (৳) *", "পরিমাণ (৳) *"), lang)); form.addView(amtEt)
        form.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Commission Earned (৳)", "কমিশন (৳)"), lang)); form.addView(commEt)
        form.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Customer Name", "ক্রেতার নাম"), lang)); form.addView(custEt)

        val stRow = UiKit.hBox(context)
        stRow.addView(UiKit.chip(context, I18n.pick(lang, "Paid", "পরিশোধ"), payStatus == "paid") { payStatus = "paid"; onDataChanged() })
        stRow.addHSpace(context, 8)
        stRow.addView(UiKit.chip(context, I18n.pick(lang, "Due (Baki)", "বাকি"), payStatus == "due") { payStatus = "due"; onDataChanged() })
        form.addSpace(context, 6)
        form.addView(stRow)
        form.addView(syncCb)
        form.addSpace(context, 8)

        form.addView(UiKit.goldBtn(context, I18n.pick(lang, "Save Recharge", "রিচার্জ সেভ করুন")) {
            val cleanPhone = FormatUtil.clampString(phoneEt.text.toString(), 20)
            val cleanCust = FormatUtil.clampString(custEt.text.toString(), 100)
            val amt = FormatUtil.clampPositive(FormatUtil.parseDouble(amtEt.text.toString()), 1000000.0)
            val comm = FormatUtil.clampPositive(FormatUtil.parseDouble(commEt.text.toString()), 100000.0)
            if (!FormatUtil.PHONE_REGEX.matches(cleanPhone) || amt <= 0) {
                UiKit.toast(context, I18n.pick(lang, "Enter valid phone & amount.", "সঠিক মোবাইল নম্বর ও টাকা দিন।"))
                return@goldBtn
            }
            if (payStatus == "due" && syncCb.isChecked && cleanCust.isEmpty()) {
                UiKit.toast(context, I18n.pick(lang, "Enter customer name for due entry.", "বাকির জন্য ক্রেতার নাম দিন।"))
                return@goldBtn
            }
            val opLabel = I18n.operatorLabel(operator, lang)
            val packLabel = I18n.packTypeLabel(packType, lang)
            db.saveRecharge(Recharge(FormatUtil.generateDocId("rec"), operator, packType, cleanPhone, cleanCust, amt, comm, payStatus, "", today))
            if (syncCb.isChecked && payStatus == "paid") {
                db.saveTransaction(Transaction(FormatUtil.generateDocId("tx"), "other_income", "flexiload_$operator", "$opLabel $packLabel ($cleanPhone)", amt, "cash", cleanCust.ifEmpty { "Recharge" }, cleanPhone, "", "", today))
            } else if (syncCb.isChecked && payStatus == "due") {
                db.saveDue(CustomerDue(FormatUtil.generateDocId("due"), cleanCust, cleanPhone, "$opLabel $packLabel ($cleanPhone)", amt, 0.0, amt, "unpaid"))
            }
            UiKit.toast(context, I18n.pick(lang, "Recharge saved!", "সেভ হয়েছে!"))
            onDataChanged()
        })
        root.addView(form)

        // Filter bar
        val fScroll = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false }
        val fRow = UiKit.hBox(context)
        fRow.addView(UiKit.chip(context, I18n.pick(lang, "All", "সব"), filterOp == "all") { filterOp = "all"; onDataChanged() })
        I18n.OPERATORS.forEach { op ->
            fRow.addHSpace(context, 6)
            fRow.addView(UiKit.chip(context, I18n.operatorLabel(op, lang), filterOp == op) { filterOp = op; onDataChanged() })
        }
        fScroll.addView(fRow)
        root.addView(fScroll)
        root.addSpace(context, 8)

        val filtered = recharges.filter { filterOp == "all" || it.operator == filterOp }
        if (filtered.isEmpty()) {
            root.addView(UiKit.emptyState(context, I18n.pick(lang, "No recharge entries yet.", "কোনো রিচার্জ তথ্য নেই।"), lang))
        } else {
            filtered.take(40).forEach { r ->
                val c = UiKit.card(context, 12)
                val row = UiKit.hBox(context)
                val left = UiKit.vBox(context)
                left.addView(UiKit.text(context, "${I18n.operatorLabel(r.operator, lang)} · ${I18n.packTypeLabel(r.packType, lang)} · ${r.phone}", 13f, UiColors.NAVY, bold = true, lang = lang))
                left.addView(UiKit.text(context, "${r.occurredAt} · Comm: ${FormatUtil.formatBDT(r.commission)}" + if (r.customerName.isNotEmpty()) " · ${r.customerName}" else "", 11f, UiColors.TEXT_MUTED, mono = true))
                row.addView(left, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                row.addView(UiKit.text(context, FormatUtil.formatBDT(r.amount), 14f, UiColors.NAVY, bold = true, mono = true))
                c.addView(row)
                c.addSpace(context, 6)
                val bRow = UiKit.hBox(context)
                if (r.paymentStatus == "due") {
                    bRow.addView(UiKit.badge(context, I18n.pick(lang, "DUE", "বাকি"), UiColors.RED_SOFT, UiColors.RED))
                    bRow.addHSpace(context, 8)
                    bRow.addView(UiKit.safeButton(context, I18n.pick(lang, "Mark Paid", "পরিশোধ"), UiColors.EMERALD_SOFT, UiColors.EMERALD, UiColors.EMERALD, minHeightDp = 40, sizeSp = 12f) {
                        db.saveRecharge(r.copy(paymentStatus = "paid"))
                        onDataChanged()
                    })
                } else {
                    bRow.addView(UiKit.badge(context, I18n.pick(lang, "PAID", "পরিশোধ"), UiColors.EMERALD_SOFT, UiColors.EMERALD))
                }
                bRow.addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
                bRow.addView(UiKit.dangerBtn(context, "×") {
                    UiKit.confirmDelete(context, lang, r.phone) { db.deleteRecharge(r.id); onDataChanged() }
                })
                c.addView(bRow)
                root.addView(c)
            }
        }
        return root
    }
}
