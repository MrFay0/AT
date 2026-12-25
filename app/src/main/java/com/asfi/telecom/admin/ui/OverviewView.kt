package com.asfi.telecom.admin.ui

import android.content.Context
import android.graphics.Color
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
    private val onDataChanged: () -> Unit,
    private val onOpenScanner: () -> Unit = {}
) {
    private var dateRange: String = "today" // today, month, all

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

        val totalIncome = scopedTx.filter { it.type != "expense" }.sumOf { it.amount }
        val totalExpenses = scopedTx.filter { it.type == "expense" }.sumOf { it.amount }
        val netCashflow = totalIncome - totalExpenses
        val totalDue = dues.sumOf { it.dueAmount }
        val cashIn = scopedTx.filter { it.type != "expense" && it.paymentMethod == "cash" }.sumOf { it.amount }
        val bkashIn = scopedTx.filter { it.type != "expense" && it.paymentMethod == "bkash" }.sumOf { it.amount }
        val nagadIn = scopedTx.filter { it.type != "expense" && it.paymentMethod == "nagad" }.sumOf { it.amount }
        val totalUnits = products.sumOf { it.stock }
        val stockValue = products.sumOf { it.price * it.stock }
        val lowStock = products.count { it.stock <= 5 }
        val pendingOrders = orders.count { it.status == "pending" || it.status == "confirmed" }
        val activeRepairs = repairs.count { it.status != "completed" && it.status != "cancelled" }

        // Clean Header + Date Filter + Export
        val headerRow = UiKit.hBox(context)
        val titleCol = UiKit.vBox(context)
        titleCol.addView(UiKit.text(context, I18n.pick(lang, "Shop Dashboard", "ড্যাশবোর্ড"), 20f, UiColors.NAVY, bold = true, lang = lang))
        titleCol.addView(UiKit.text(context, todayStr, 11f, UiColors.TEXT_MUTED, mono = true))
        headerRow.addView(titleCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        headerRow.addView(UiKit.outlineBtn(context, I18n.pick(lang, "CSV", "CSV"), minHeightDp = 42) {
            exportCsv(scopedTx)
        })
        root.addView(headerRow)
        root.addSpace(context, 10)

        // Date Range Pills
        val rangeRow = UiKit.hBox(context)
        listOf(
            "today" to I18n.pick(lang, "Today", "আজকে"),
            "month" to I18n.pick(lang, "This Month", "এই মাস"),
            "all" to I18n.pick(lang, "All Time", "সর্বমোট")
        ).forEachIndexed { idx, (id, lbl) ->
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            if (idx > 0) lp.leftMargin = context.dp(6)
            rangeRow.addView(UiKit.chip(context, lbl, dateRange == id) {
                dateRange = id
                onDataChanged()
            }, lp)
        }
        root.addView(rangeRow)
        root.addSpace(context, 12)

        // Starter catalog CTA if empty
        if (products.isEmpty()) {
            val seedCard = UiKit.card(context, 14, UiColors.GOLD_SOFT, UiColors.GOLD)
            seedCard.addView(UiKit.text(context, I18n.pick(lang, "Load Starter Shop Catalog", "প্রাথমিক পণ্য লোড করুন"), 14f, UiColors.NAVY, bold = true, lang = lang))
            seedCard.addSpace(context, 6)
            seedCard.addView(UiKit.navyBtn(context, I18n.pick(lang, "Load Sample Products", "লোড করুন")) {
                db.seedStarterIfEmpty(queueSync = true)
                UiKit.toast(context, I18n.pick(lang, "Starter catalog loaded!", "তালিকা লোড হয়েছে!"))
                onDataChanged()
            })
            root.addView(seedCard)
        }

        // Unified Hero Financial Card
        val hero = UiKit.heroCard(context, 16, 12)
        val hTop = UiKit.hBox(context)
        val hLeft = UiKit.vBox(context)
        hLeft.addView(UiKit.text(context, I18n.pick(lang, "Total Income", "মোট আয়"), 11.5f, Color.parseColor("#CBD5E1"), bold = true, lang = lang))
        hLeft.addView(UiKit.text(context, FormatUtil.formatBDT(totalIncome), 28f, UiColors.GOLD, bold = true, mono = true))
        hTop.addView(hLeft, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val netBadgeBg = if (netCashflow >= 0) Color.parseColor("#114B3E") else Color.parseColor("#5C1C23")
        val netBadgeFg = if (netCashflow >= 0) Color.parseColor("#6EE7B7") else Color.parseColor("#FCA5A5")
        hTop.addView(UiKit.badge(context, "Net ${FormatUtil.formatCompact(netCashflow)}", netBadgeBg, netBadgeFg, mono = true))
        hero.addView(hTop)

        hero.addSpace(context, 12)
        hero.addView(View(context).apply {
            setBackgroundColor(Color.parseColor("#244169"))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, context.dp(1))
        })
        hero.addSpace(context, 10)

        val payRow = UiKit.hBox(context)
        listOf(
            Triple(I18n.pick(lang, "Cash", "নগদ"), FormatUtil.formatCompact(cashIn), Color.parseColor("#6EE7B7")),
            Triple("bKash", FormatUtil.formatCompact(bkashIn), UiColors.WHITE),
            Triple("Nagad", FormatUtil.formatCompact(nagadIn), Color.parseColor("#FDBA74"))
        ).forEachIndexed { idx, (lbl, v, col) ->
            val colBox = UiKit.vBox(context).apply { gravity = Gravity.CENTER }
            colBox.addView(UiKit.text(context, lbl, 10.5f, Color.parseColor("#94A3B8")))
            colBox.addView(UiKit.text(context, v, 14f, col, bold = true, mono = true))
            payRow.addView(colBox, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            if (idx < 2) {
                payRow.addView(View(context).apply {
                    setBackgroundColor(Color.parseColor("#244169"))
                    layoutParams = LinearLayout.LayoutParams(context.dp(1), context.dp(26))
                })
            }
        }
        hero.addView(payRow)
        root.addView(hero)

        // Compact KPI Strip: Expenses + Due (Baki) + Stock Value
        val kpiRow = UiKit.hBox(context)
        kpiRow.addView(
            UiKit.kpiCard(context, I18n.pick(lang, "Expenses", "খরচ"), FormatUtil.formatCompact(totalExpenses), UiColors.RED),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = context.dp(8) }
        )
        kpiRow.addView(
            UiKit.kpiCard(context, I18n.pick(lang, "Due (Baki)", "বাকি"), FormatUtil.formatCompact(totalDue), UiColors.ORANGE),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = context.dp(8) }
        )
        kpiRow.addView(
            UiKit.kpiCard(context, I18n.pick(lang, "Stock ($totalUnits)", "স্টক ($totalUnits)"), FormatUtil.formatCompact(stockValue), UiColors.NAVY).apply {
                isClickable = true
                setOnClickListener { onNavigateTab("inventory") }
            },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        root.addView(kpiRow)
        root.addSpace(context, 14)

        // Simple 2x2 Quick Actions Grid
        root.addView(UiKit.sectionTitle(context, I18n.pick(lang, "Quick Actions", "দ্রুত কাজ"), lang))
        root.addSpace(context, 8)
        val qa1 = UiKit.hBox(context)
        qa1.addView(
            quickTile("barcode", I18n.pick(lang, "Scan & Sell", "স্ক্যান ও বিক্রয়"), UiColors.GOLD_SOFT, UiColors.NAVY) { onOpenScanner() },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = context.dp(8) }
        )
        qa1.addView(
            quickTile("box", I18n.pick(lang, "Manage Stock", "স্টক পরিচালনা"), UiColors.NAVY_SOFT, UiColors.NAVY) { onNavigateTab("inventory") },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        root.addView(qa1)
        root.addSpace(context, 8)
        val qa2 = UiKit.hBox(context)
        qa2.addView(
            quickTile("cash", I18n.pick(lang, "Log Expense", "খরচ লিখুন"), UiColors.RED_BG, UiColors.RED) { onNavigateTab("expenses") },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = context.dp(8) }
        )
        qa2.addView(
            quickTile("wallet", I18n.pick(lang, "Due (Baki)", "বাকি খাতা"), UiColors.ORANGE_SOFT, UiColors.ORANGE) { onNavigateTab("dues") },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        root.addView(qa2)
        root.addSpace(context, 14)

        // Status Alerts Strip
        val alertRow = UiKit.hBox(context)
        alertRow.addView(alertTile(I18n.pick(lang, "Low Stock", "কম স্টক"), lowStock, if (lowStock > 0) UiColors.ORANGE else UiColors.EMERALD) { onNavigateTab("inventory") }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = context.dp(6) })
        alertRow.addView(alertTile(I18n.pick(lang, "Orders", "অর্ডার"), pendingOrders, if (pendingOrders > 0) UiColors.BLUE else UiColors.TEXT_MUTED) { onNavigateTab("catalog") }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = context.dp(6) })
        alertRow.addView(alertTile(I18n.pick(lang, "Repairs", "সার্ভিসিং"), activeRepairs, if (activeRepairs > 0) UiColors.NAVY else UiColors.TEXT_MUTED) { onNavigateTab("catalog") }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(alertRow)
        root.addSpace(context, 12)

        // Owner Private Profit Vault (compact & clean)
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
            val trueNet = (grossSales - cogs) - totalExpenses
            val hidden = prefs.hideProfit
            val mask: (String) -> String = { if (hidden) "••••" else it }

            val vaultCard = UiKit.card(context, 14)
            val vHead = UiKit.hBox(context)
            vHead.addView(
                UiKit.text(context, I18n.pick(lang, "Private Profit", "গোপন লাভ-ক্ষতি"), 13.5f, UiColors.NAVY, bold = true, lang = lang),
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            )
            vHead.addView(
                UiKit.softBtn(
                    context,
                    if (hidden) I18n.pick(lang, "Show", "দেখুন") else I18n.pick(lang, "Hide", "লুকান"),
                    UiColors.NAVY, UiColors.GOLD, minHeightDp = 40
                ) { prefs.hideProfit = !prefs.hideProfit; onDataChanged() }
            )
            vaultCard.addView(vHead)
            vaultCard.addSpace(context, 8)
            val vr = UiKit.hBox(context)
            vr.addView(miniStat(I18n.pick(lang, "POS Sales", "POS বিক্রয়"), mask(FormatUtil.formatCompact(grossSales)), UiColors.NAVY), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            vr.addView(miniStat("COGS", mask(FormatUtil.formatCompact(cogs)), UiColors.TEXT_SECONDARY), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            vr.addView(miniStat(I18n.pick(lang, "True Net", "আসল লাভ"), mask(FormatUtil.formatCompact(trueNet)), if (hidden || trueNet >= 0) UiColors.EMERALD else UiColors.RED), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            vaultCard.addView(vr)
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
        chHead.addView(UiKit.badge(context, I18n.pick(lang, "In", "আয়"), UiColors.EMERALD_BG, UiColors.EMERALD))
        chHead.addHSpace(context, 6)
        chHead.addView(UiKit.badge(context, I18n.pick(lang, "Out", "ব্যয়"), UiColors.RED_BG, UiColors.RED))
        chartCard.addView(chHead)
        chartCard.addSpace(context, 8)
        chartCard.addView(CashflowChartView(context, days))
        root.addView(chartCard)

        // Recent Activity
        root.addSpace(context, 4)
        root.addView(UiKit.sectionTitle(context, I18n.pick(lang, "Recent Activity", "সাম্প্রতিক হিসাব"), lang, I18n.pick(lang, "New Sale", "বিক্রয়")) {
            onNavigateTab("sales")
        })
        root.addSpace(context, 6)
        if (scopedTx.isEmpty()) {
            root.addView(UiKit.emptyState(context, I18n.pick(lang, "No entries in this period yet.", "এই সময়ে কোনো হিসাব নেই।"), lang, "chart"))
        } else {
            scopedTx.take(12).forEach { tx ->
                val isExp = tx.type == "expense"
                val item = UiKit.card(context, 12, bottomMarginDp = 8)
                val row = UiKit.hBox(context)
                val dot = AppIconView(
                    context,
                    if (isExp) "cash" else "bag",
                    if (isExp) UiColors.RED else UiColors.EMERALD
                ).apply {
                    setCompatBackground(roundedBg(context, if (isExp) UiColors.RED_BG else UiColors.EMERALD_BG, 0, 0, 10))
                    setPadding(context.dp(9), context.dp(9), context.dp(9), context.dp(9))
                    layoutParams = LinearLayout.LayoutParams(context.dp(38), context.dp(38)).apply { rightMargin = context.dp(10) }
                }
                row.addView(dot)
                val left = UiKit.vBox(context)
                left.addView(UiKit.text(context, tx.title, 13f, UiColors.TEXT_PRIMARY, bold = true, lang = lang, maxLines = 1))
                left.addView(UiKit.text(context, "${tx.occurredAt} · ${I18n.paymentMethodLabel(tx.paymentMethod, lang)}", 11f, UiColors.TEXT_MUTED, lang = lang))
                row.addView(left, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                row.addView(UiKit.text(context, (if (isExp) "-" else "+") + FormatUtil.formatBDT(tx.amount), 14f, if (isExp) UiColors.RED else UiColors.EMERALD, bold = true, mono = true))
                item.addView(row)
                root.addView(item)
            }
        }
        return root
    }

    private fun quickTile(iconKind: String, label: String, iconBg: Int, iconColor: Int, onClick: () -> Unit): LinearLayout =
        UiKit.hBox(context).apply {
            setCompatBackground(roundedBg(context, UiColors.WHITE, UiColors.BORDER, 1, 14))
            setPadding(context.dp(12), context.dp(12), context.dp(12), context.dp(12))
            minimumHeight = context.dp(60)
            isClickable = true
            setOnClickListener { onClick() }
            addView(AppIconView(context, iconKind, iconColor, UiColors.RED).apply {
                setCompatBackground(roundedBg(context, iconBg, 0, 0, 10))
                setPadding(context.dp(8), context.dp(8), context.dp(8), context.dp(8))
                layoutParams = LinearLayout.LayoutParams(context.dp(38), context.dp(38)).apply { rightMargin = context.dp(10) }
            })
            addView(UiKit.text(context, label, 12.5f, UiColors.NAVY, bold = true, maxLines = 2))
        }

    private fun miniStat(label: String, value: String, color: Int): LinearLayout = UiKit.vBox(context).apply {
        addView(UiKit.text(context, label, 10.5f, UiColors.TEXT_MUTED))
        addView(UiKit.text(context, value, 14.5f, color, bold = true, mono = true))
    }

    private fun alertTile(label: String, count: Int, accent: Int, onClick: () -> Unit): LinearLayout =
        UiKit.vBox(context, 11).apply {
            gravity = Gravity.CENTER
            setCompatBackground(roundedBg(context, UiColors.WHITE, UiColors.BORDER, 1, 14))
            isClickable = true
            setOnClickListener { onClick() }
            addView(UiKit.text(context, count.toString(), 20f, accent, bold = true, mono = true))
            addView(UiKit.text(context, label, 11f, UiColors.TEXT_SECONDARY, bold = true, maxLines = 1))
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
