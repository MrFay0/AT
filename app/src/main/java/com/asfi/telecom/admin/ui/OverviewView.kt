package com.asfi.telecom.admin.ui

import android.content.Context
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import com.asfi.telecom.admin.data.AsfiDbHelper
import com.asfi.telecom.admin.data.SessionPrefs
import com.asfi.telecom.admin.model.FormatUtil
import com.asfi.telecom.admin.util.I18n
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class OverviewScreen(
    private val context: Context,
    private val db: AsfiDbHelper,
    private val prefs: SessionPrefs,
    private val onNavigateTab: (String) -> Unit,
    private val onDataChanged: () -> Unit
) {
    private var dateRange: String = "all" // today, month, all

    fun build(): View {
        val lang = prefs.lang
        val root = UiKit.vBox(context, 14)

        val transactions = db.getTransactions()
        val dues = db.getDues()
        val products = db.getProducts()
        val orders = db.getOrders()
        val repairs = db.getRepairs()
        val profitLogs = db.getSaleProfitLogs()
        val costsMap = db.getProductCostsMap()

        val todayStr = FormatUtil.todayIsoDate()
        val monthPrefix = todayStr.take(7)

        val scopedTx = when (dateRange) {
            "today" -> transactions.filter { it.occurredAt == todayStr }
            "month" -> transactions.filter { it.occurredAt.startsWith(monthPrefix) }
            else -> transactions
        }

        val todaySales = transactions.filter { it.occurredAt == todayStr && it.type != "expense" }.sumOf { it.amount }
        val totalIncome = scopedTx.filter { it.type != "expense" }.sumOf { it.amount }
        val totalExpenses = scopedTx.filter { it.type == "expense" }.sumOf { it.amount }
        val netProfit = totalIncome - totalExpenses
        val totalDue = dues.sumOf { it.dueAmount }
        val cashIn = scopedTx.filter { it.type != "expense" && it.paymentMethod == "cash" }.sumOf { it.amount }
        val bkashIn = scopedTx.filter { it.type != "expense" && it.paymentMethod == "bkash" }.sumOf { it.amount }
        val nagadIn = scopedTx.filter { it.type != "expense" && it.paymentMethod == "nagad" }.sumOf { it.amount }

        // Header + Date Range + CSV
        val headerRow = UiKit.hBox(context)
        headerRow.addView(
            UiKit.text(context, I18n.pick(lang, "Overview", "সারাংশ"), 19f, UiColors.NAVY, bold = true, lang = lang),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        headerRow.addView(
            UiKit.outlineBtn(context, I18n.pick(lang, "Export CSV", "CSV")) {
                exportCsv(scopedTx)
            }
        )
        root.addView(headerRow)
        root.addSpace(context, 10)

        val rangeRow = UiKit.hBox(context)
        listOf(
            "today" to I18n.pick(lang, "Today", "আজকে"),
            "month" to I18n.pick(lang, "This Month", "এই মাস"),
            "all" to I18n.pick(lang, "All Time", "সর্বমোট")
        ).forEachIndexed { idx, (id, lbl) ->
            val chip = UiKit.chip(context, lbl, dateRange == id) {
                dateRange = id
                onDataChanged()
            }
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            if (idx > 0) lp.leftMargin = context.dp(6)
            rangeRow.addView(chip, lp)
        }
        root.addView(rangeRow)
        root.addSpace(context, 12)

        // Seed banner if empty
        if (products.isEmpty()) {
            val seedCard = UiKit.card(context, 14, UiColors.GOLD_SOFT, UiColors.GOLD)
            seedCard.addView(UiKit.text(context, I18n.pick(lang, "Load Starter Shop Catalog", "প্রাথমিক পণ্য ও অফার লোড করুন"), 14f, UiColors.NAVY, bold = true, lang = lang))
            seedCard.addSpace(context, 4)
            seedCard.addView(UiKit.text(context, I18n.pick(lang, "Seed starter accessories, repair services, flash deals, banners, and coupons.", "এক ক্লিকে দোকানের প্রাথমিক পণ্য, সার্ভিস, ফ্ল্যাশ ডিল এবং কুপন লোড করুন।"), 12f, UiColors.TEXT_SECONDARY, lang = lang))
            seedCard.addSpace(context, 8)
            seedCard.addView(UiKit.navyBtn(context, I18n.pick(lang, "Load Starter Catalog", "লোড করুন")) {
                db.seedStarterIfEmpty(queueSync = true)
                UiKit.toast(context, I18n.pick(lang, "Starter catalog loaded!", "তালিকা লোড হয়েছে!"))
                onDataChanged()
            })
            root.addView(seedCard)
        }

        // KPI Grid (2x2 + full-width Net Profit)
        val row1 = UiKit.hBox(context)
        row1.addView(
            UiKit.kpiCard(context, I18n.pick(lang, "Today's Sales", "আজকের বিক্রয়"), FormatUtil.formatBDT(todaySales), UiColors.NAVY),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = context.dp(8) }
        )
        row1.addView(
            UiKit.kpiCard(context, I18n.pick(lang, "Total Income", "মোট আয়"), FormatUtil.formatBDT(totalIncome), UiColors.EMERALD),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        root.addView(row1)
        root.addSpace(context, 8)

        val row2 = UiKit.hBox(context)
        row2.addView(
            UiKit.kpiCard(context, I18n.pick(lang, "Expenses", "মোট খরচ"), FormatUtil.formatBDT(totalExpenses), UiColors.RED),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = context.dp(8) }
        )
        row2.addView(
            UiKit.kpiCard(context, I18n.pick(lang, "Due (Baki)", "মোট বাকি"), FormatUtil.formatBDT(totalDue), UiColors.ORANGE),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        root.addView(row2)
        root.addSpace(context, 8)

        root.addView(
            UiKit.kpiCard(
                context,
                I18n.pick(lang, "Net Cashflow (Income - Expenses)", "নিট আয় (আয় - খরচ)"),
                FormatUtil.formatBDT(netProfit),
                if (netProfit >= 0) UiColors.GOLD else UiColors.RED_SOFT,
                bgColor = UiColors.NAVY,
                titleColor = UiColors.BORDER_STRONG,
                borderColor = UiColors.NAVY
            )
        )
        root.addSpace(context, 10)

        // Payment Breakdown
        val payCard = UiKit.card(context, 12)
        val payRow = UiKit.hBox(context)
        listOf(
            Triple(I18n.pick(lang, "Cash", "নগদ"), FormatUtil.formatBDT(cashIn), UiColors.EMERALD),
            Triple("bKash", FormatUtil.formatBDT(bkashIn), UiColors.NAVY),
            Triple("Nagad", FormatUtil.formatBDT(nagadIn), UiColors.ORANGE)
        ).forEachIndexed { idx, (lbl, v, col) ->
            val box = UiKit.vBox(context, 0).apply { gravity = Gravity.CENTER }
            box.addView(UiKit.text(context, lbl, 11f, UiColors.TEXT_MUTED))
            box.addView(UiKit.text(context, v, 14f, col, bold = true, mono = true))
            payRow.addView(box, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            if (idx < 2) {
                payRow.addView(View(context).apply {
                    setBackgroundColor(UiColors.BORDER)
                    layoutParams = LinearLayout.LayoutParams(context.dp(1), context.dp(28))
                })
            }
        }
        payCard.addView(payRow)
        root.addView(payCard)

        // Owner Private Profit Vault
        if (prefs.isOwnerMode) {
            val scopedLogs = when (dateRange) {
                "today" -> profitLogs.filter { it.occurredAt == todayStr }
                "month" -> profitLogs.filter { it.occurredAt.startsWith(monthPrefix) }
                else -> profitLogs
            }
            var grossSales = 0.0
            var cogs = 0.0
            for (log in scopedLogs) {
                grossSales += log.totalSellAmount
                for (it in log.items) {
                    val unitCost = if (it.unitCostSnapshot >= 0) it.unitCostSnapshot else (costsMap[it.productId] ?: 0.0)
                    cogs += unitCost * it.qty
                }
            }
            val grossProfit = grossSales - cogs
            val trueNet = grossProfit - totalExpenses
            val hidden = prefs.hideProfit
            val mask: (String) -> String = { if (hidden) "••••" else it }

            val vaultCard = UiKit.card(context, 14)
            val vHead = UiKit.hBox(context)
            vHead.addView(
                UiKit.text(context, I18n.pick(lang, "Owner Private Profit", "মালিকের গোপন লাভ-ক্ষতি"), 14f, UiColors.NAVY, bold = true, lang = lang),
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            )
            vHead.addView(
                UiKit.safeButton(
                    context,
                    if (hidden) I18n.pick(lang, "Show", "দেখুন") else I18n.pick(lang, "Hide", "লুকান"),
                    UiColors.NAVY,
                    UiColors.GOLD,
                    minHeightDp = 40,
                    sizeSp = 12f
                ) {
                    prefs.hideProfit = !prefs.hideProfit
                    onDataChanged()
                }
            )
            vaultCard.addView(vHead)
            vaultCard.addView(UiKit.divider(context))
            val vr1 = UiKit.hBox(context)
            vr1.addView(miniStat(I18n.pick(lang, "POS Sales", "POS বিক্রয়"), mask(FormatUtil.formatBDT(grossSales)), UiColors.NAVY), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            vr1.addView(miniStat("COGS", mask(FormatUtil.formatBDT(cogs)), UiColors.TEXT_SECONDARY), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            vr1.addView(miniStat(I18n.pick(lang, "True Net", "আসল লাভ"), mask(FormatUtil.formatBDT(trueNet)), if (hidden || trueNet >= 0) UiColors.EMERALD else UiColors.RED), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            vaultCard.addView(vr1)
            root.addView(vaultCard)
        }

        // 7-Day Cashflow Chart
        val days = ArrayList<DayCashflow>()
        val isoFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val lblFmt = SimpleDateFormat("MM/dd", Locale.US)
        for (i in 6 downTo 0) {
            val cal = Calendar.getInstance()
            cal.add(Calendar.DAY_OF_YEAR, -i)
            val iso = isoFmt.format(cal.time)
            val lbl = lblFmt.format(cal.time)
            val inc = transactions.filter { it.occurredAt == iso && it.type != "expense" }.sumOf { it.amount }
            val exp = transactions.filter { it.occurredAt == iso && it.type == "expense" }.sumOf { it.amount }
            days.add(DayCashflow(iso, lbl, inc, exp))
        }
        val chartCard = UiKit.card(context, 14)
        val chHead = UiKit.hBox(context)
        chHead.addView(
            UiKit.text(context, I18n.pick(lang, "7-Day Cashflow", "৭ দিনের আয়-ব্যয়"), 14f, UiColors.NAVY, bold = true, lang = lang),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        chHead.addView(UiKit.badge(context, I18n.pick(lang, "In", "আয়"), UiColors.EMERALD_SOFT, UiColors.EMERALD))
        chHead.addHSpace(context, 6)
        chHead.addView(UiKit.badge(context, I18n.pick(lang, "Out", "ব্যয়"), UiColors.RED_SOFT, UiColors.RED))
        chartCard.addView(chHead)
        chartCard.addSpace(context, 8)
        chartCard.addView(CashflowChartView(context, days))
        root.addView(chartCard)

        // Alerts Strip
        val lowStock = products.count { it.stock <= 5 }
        val pendingOrders = orders.count { it.status == "pending" || it.status == "confirmed" }
        val activeRepairs = repairs.count { it.status != "completed" && it.status != "cancelled" }

        val alertRow = UiKit.hBox(context)
        alertRow.addView(alertTile(I18n.pick(lang, "Low Stock", "কম স্টক"), lowStock, if (lowStock > 0) UiColors.ORANGE else UiColors.EMERALD) { onNavigateTab("restock") }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = context.dp(6) })
        alertRow.addView(alertTile(I18n.pick(lang, "Orders", "অর্ডার"), pendingOrders, if (pendingOrders > 0) UiColors.BLUE else UiColors.TEXT_MUTED) { onNavigateTab("catalog") }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = context.dp(6) })
        alertRow.addView(alertTile(I18n.pick(lang, "Repairs", "সার্ভিসিং"), activeRepairs, if (activeRepairs > 0) UiColors.NAVY else UiColors.TEXT_MUTED) { onNavigateTab("catalog") }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(alertRow)
        root.addSpace(context, 12)

        // Quick Actions
        val qRow = UiKit.hBox(context)
        qRow.addView(UiKit.goldBtn(context, I18n.pick(lang, "+ New Sale", "+ নতুন বিক্রয়")) { onNavigateTab("sales") }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = context.dp(8) })
        qRow.addView(UiKit.navyBtn(context, I18n.pick(lang, "+ Restock", "+ রিস্টক")) { onNavigateTab("restock") }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(qRow)
        root.addSpace(context, 14)

        // Recent Ledger
        root.addView(UiKit.text(context, I18n.pick(lang, "Recent Ledger", "সাম্প্রতিক হিসাব"), 14f, UiColors.NAVY, bold = true, lang = lang))
        root.addSpace(context, 8)
        if (scopedTx.isEmpty()) {
            root.addView(UiKit.emptyState(context, I18n.pick(lang, "No transactions yet. Record a sale in POS or an expense.", "এখনো কোনো হিসাব নেই। বিক্রয় বা খরচ যোগ করুন।"), lang))
        } else {
            scopedTx.take(15).forEach { tx ->
                val item = UiKit.card(context, 12)
                val top = UiKit.hBox(context)
                val left = UiKit.vBox(context)
                left.addView(UiKit.text(context, tx.title, 13f, UiColors.TEXT_PRIMARY, bold = true, lang = lang))
                left.addView(UiKit.text(context, "${tx.occurredAt} · ${I18n.txTypeLabel(tx.type, lang)} · ${I18n.paymentMethodLabel(tx.paymentMethod, lang)}", 11f, UiColors.TEXT_MUTED, lang = lang))
                top.addView(left, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                val isExp = tx.type == "expense"
                top.addView(UiKit.text(context, (if (isExp) "-" else "+") + FormatUtil.formatBDT(tx.amount), 14f, if (isExp) UiColors.RED else UiColors.EMERALD, bold = true, mono = true))
                item.addView(top)
                root.addView(item)
            }
        }
        return root
    }

    private fun miniStat(label: String, value: String, color: Int): LinearLayout = UiKit.vBox(context).apply {
        addView(UiKit.text(context, label, 10f, UiColors.TEXT_MUTED))
        addView(UiKit.text(context, value, 14f, color, bold = true, mono = true))
    }

    private fun alertTile(label: String, count: Int, accent: Int, onClick: () -> Unit): LinearLayout =
        UiKit.vBox(context, 10).apply {
            gravity = Gravity.CENTER
            setCompatBackground(roundedBg(context, UiColors.WHITE, UiColors.BORDER, 1, 10))
            isClickable = true
            setOnClickListener { onClick() }
            addView(UiKit.text(context, count.toString(), 18f, accent, bold = true, mono = true))
            addView(UiKit.text(context, label, 11f, UiColors.TEXT_SECONDARY, bold = true))
        }

    private fun exportCsv(list: List<com.asfi.telecom.admin.model.Transaction>) {
        if (list.isEmpty()) {
            UiKit.toast(context, I18n.pick(prefs.lang, "No entries to export.", "কোনো তথ্য নেই।"))
            return
        }
        val sb = StringBuilder("Date,Type,Category,Title,Customer,Phone,PaymentMethod,Amount\n")
        for (tx in list) {
            val amt = if (tx.type == "expense") -tx.amount else tx.amount
            val clean = { s: String -> "\"" + s.replace("\"", "\"\"") + "\"" }
            sb.append("${tx.occurredAt},${tx.type},${clean(tx.category)},${clean(tx.title)},${clean(tx.customerName)},${clean(tx.phone)},${tx.paymentMethod},$amt\n")
        }
        UiKit.shareText(context, "Asfi Telecom Ledger CSV", sb.toString())
    }
}
