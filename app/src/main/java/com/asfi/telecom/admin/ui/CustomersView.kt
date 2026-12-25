package com.asfi.telecom.admin.ui

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import com.asfi.telecom.admin.data.AsfiDbHelper
import com.asfi.telecom.admin.data.SessionPrefs
import com.asfi.telecom.admin.model.CustomerRecord
import com.asfi.telecom.admin.model.FormatUtil
import com.asfi.telecom.admin.util.I18n
import com.asfi.telecom.admin.util.PhoneUtil

/**
 * Unified Customer Profiles hub merging Sales, Dues, Orders & Repairs automatically
 * by normalized phone number. Supports single-column phone layout AND split-pane tablet/landscape!
 */
class CustomersScreen(
    private val context: Context,
    private val db: AsfiDbHelper,
    private val prefs: SessionPrefs,
    private val onDataChanged: () -> Unit,
    private val onOpenDuesForPhone: (String) -> Unit = {}
) {
    data class TimelineEntry(
        val kind: String, // sale | due | repair | order
        val title: String,
        val subtitle: String,
        val amount: Double,
        val dateIso: String,
        val badgeText: String,
        val badgeBg: Int,
        val badgeFg: Int
    )

    data class MergedCustomer(
        val key: String, // normalized phone
        val displayPhone: String,
        val name: String,
        val totalSpent: Double,
        val visitCount: Int,
        val outstandingDue: Double,
        val activeRepairs: Int,
        val lastDate: String,
        val address: String,
        val notes: String,
        val creditLimit: Double,
        val timeline: List<TimelineEntry>
    )

    private var search = ""
    private var filterMode = "all" // all | repeat | due | repair
    private var selectedPhoneKey: String = ""
    private var timelineFilter = "all" // all | sale | due | repair

    fun openCustomerByPhone(rawPhone: String) {
        val key = PhoneUtil.normalizePhone(rawPhone)
        if (key.isNotEmpty()) {
            selectedPhoneKey = key
            timelineFilter = "all"
            onDataChanged()
        }
    }

    fun build(isWideSplit: Boolean = false): View {
        val lang = prefs.lang
        val mergedAll = buildMergedCustomers()
        val repeatCount = mergedAll.count { it.visitCount >= 2 }
        val owingCount = mergedAll.count { it.outstandingDue > 0.0 }

        val q = search.trim().lowercase()
        val filtered = mergedAll
            .filter {
                when (filterMode) {
                    "repeat" -> it.visitCount >= 2
                    "due" -> it.outstandingDue > 0.0
                    "repair" -> it.activeRepairs > 0
                    else -> true
                }
            }
            .filter {
                q.isEmpty() || it.name.lowercase().contains(q) || it.key.contains(q) || it.displayPhone.lowercase().contains(q)
            }

        val activeCustomer = filtered.firstOrNull { it.key == selectedPhoneKey }
            ?: mergedAll.firstOrNull { it.key == selectedPhoneKey }

        // Phone single-pane detail view if a customer is selected
        if (!isWideSplit && activeCustomer != null) {
            return buildDetailPane(activeCustomer, lang, showBackButton = true)
        }

        val listPane = UiKit.vBox(context, 14)

        val head = UiKit.hBox(context)
        val tCol = UiKit.vBox(context)
        tCol.addView(UiKit.text(context, I18n.pick(lang, "Customer Profiles", "ক্রেতা তালিকা"), 20f, UiColors.NAVY, bold = true, lang = lang))
        tCol.addView(UiKit.text(context, I18n.pick(lang, "Merged from Sales, Dues & Repairs by phone", "ফোন নম্বরে বিক্রয়, বাকি ও সার্ভিসিং একসাথে"), 11.5f, UiColors.TEXT_MUTED, lang = lang))
        head.addView(tCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        head.addView(UiKit.goldBtn(context, I18n.pick(lang, "+ Add", "+ নতুন"), minHeightDp = 42) {
            showEditCustomerDialog(null, lang)
        })
        listPane.addView(head)
        listPane.addSpace(context, 10)

        // Hero KPI Strip
        val hero = UiKit.heroCard(context, 14, 12)
        val kRow = UiKit.hBox(context)
        listOf(
            Triple(I18n.pick(lang, "Customers", "মোট ক্রেতা"), "${mergedAll.size}", Color.WHITE),
            Triple(I18n.pick(lang, "Repeat Buyers", "নিয়মিত ক্রেতা"), "$repeatCount", UiColors.GOLD),
            Triple(I18n.pick(lang, "With Due", "বাকি আছে"), "$owingCount", Color.parseColor("#FDBA74"))
        ).forEachIndexed { idx, (lbl, v, col) ->
            val colBox = UiKit.vBox(context).apply { gravity = Gravity.CENTER }
            colBox.addView(UiKit.text(context, v, 20f, col, bold = true, mono = true))
            colBox.addView(UiKit.text(context, lbl, 10.5f, Color.parseColor("#CBD5E1"), lang = lang))
            kRow.addView(colBox, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            if (idx < 2) {
                kRow.addView(View(context).apply {
                    setBackgroundColor(Color.parseColor("#244169"))
                    layoutParams = LinearLayout.LayoutParams(context.dp(1), context.dp(30))
                })
            }
        }
        hero.addView(kRow)
        listPane.addView(hero)

        // Filter Chips
        val fRow = UiKit.hBox(context)
        listOf(
            "all" to I18n.pick(lang, "All", "সব"),
            "repeat" to I18n.pick(lang, "Repeat", "নিয়মিত"),
            "due" to I18n.pick(lang, "Due", "বাকি"),
            "repair" to I18n.pick(lang, "Repair", "সার্ভিসিং")
        ).forEachIndexed { idx, (id, lbl) ->
            fRow.addView(
                UiKit.chip(context, lbl, filterMode == id) { filterMode = id; onDataChanged() },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    if (idx > 0) leftMargin = context.dp(6)
                }
            )
        }
        listPane.addView(fRow)
        listPane.addSpace(context, 10)

        // Search box
        val sCard = UiKit.card(context, 10, UiColors.WHITE, UiColors.BORDER, 12, 10)
        val searchEt = UiKit.input(context, I18n.pick(lang, "Search name or phone...", "নাম বা ফোন খুঁজুন..."), search).apply {
            setCompatBackground(roundedBg(context, UiColors.MUTED_BG, 0, 0, 10))
        }
        val sRow = UiKit.hBox(context)
        sRow.addView(searchEt, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = context.dp(6) })
        sRow.addView(UiKit.navyBtn(context, I18n.pick(lang, "Go", "খুঁজুন"), minHeightDp = 46) {
            search = searchEt.text.toString()
            onDataChanged()
        })
        sCard.addView(sRow)
        listPane.addView(sCard)

        if (filtered.isEmpty()) {
            listPane.addView(
                UiKit.emptyState(
                    context,
                    I18n.pick(lang, "No customers yet. Add phone numbers to Sales, Dues, or Repairs to build history automatically.", "এখনো কোনো ক্রেতা নেই। বিক্রয়, বাকি বা সার্ভিসিংয়ে ফোন নম্বর দিন।"),
                    lang,
                    "person"
                )
            )
        } else {
            filtered.forEach { c ->
                val isSelected = isWideSplit && c.key == (activeCustomer?.key ?: filtered.first().key)
                val card = UiKit.card(
                    context, 12,
                    if (isSelected) UiColors.NAVY_SOFT else UiColors.WHITE,
                    if (isSelected) UiColors.GOLD else UiColors.BORDER,
                    14, 8
                ).apply {
                    isClickable = true
                    setOnClickListener {
                        selectedPhoneKey = c.key
                        timelineFilter = "all"
                        onDataChanged()
                    }
                }
                val top = UiKit.hBox(context)
                val left = UiKit.vBox(context)
                left.addView(UiKit.text(context, c.name, 14.5f, UiColors.NAVY, bold = true, lang = lang, maxLines = 1))
                left.addView(UiKit.text(context, c.displayPhone, 11.5f, UiColors.TEXT_MUTED, mono = true))
                top.addView(left, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                if (c.visitCount >= 2) {
                    top.addView(UiKit.badge(context, "Repeat ×${c.visitCount}", UiColors.GOLD_SOFT, UiColors.GOLD_FG, mono = true))
                } else {
                    top.addView(UiKit.badge(context, "${c.visitCount} visit", UiColors.SLATE_SOFT, UiColors.TEXT_SECONDARY, mono = true))
                }
                card.addView(top)
                card.addSpace(context, 6)
                val stats = UiKit.hBox(context)
                stats.addView(UiKit.text(context, "${I18n.pick(lang, "Spent", "মোট")}: ${FormatUtil.formatBDT(c.totalSpent)}", 12f, UiColors.EMERALD, bold = true, mono = true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                if (c.outstandingDue > 0.0) {
                    stats.addView(UiKit.badge(context, "Due ${FormatUtil.formatCompact(c.outstandingDue)}", UiColors.ORANGE_SOFT, UiColors.ORANGE, mono = true))
                } else if (c.activeRepairs > 0) {
                    stats.addView(UiKit.badge(context, "${c.activeRepairs} Repair", UiColors.BLUE_SOFT, UiColors.BLUE))
                }
                card.addView(stats)
                listPane.addView(card)
            }
        }

        if (!isWideSplit) return listPane

        // Tablet / Landscape split-pane layout (List Left | Profile Detail Right)
        val split = UiKit.hBox(context, Gravity.TOP)
        split.addView(listPane, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val detailTarget = activeCustomer ?: filtered.firstOrNull()
        val rightPane = if (detailTarget != null) {
            buildDetailPane(detailTarget, lang, showBackButton = false)
        } else {
            UiKit.vBox(context, 16).apply {
                addView(UiKit.emptyState(context, I18n.pick(lang, "Select a customer to view repeat history.", "ইতিহাস দেখতে একজন ক্রেতা নির্বাচন করুন।"), lang, "person"))
            }
        }
        split.addView(rightPane, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.15f))
        return split
    }

    private fun buildDetailPane(c: MergedCustomer, lang: String, showBackButton: Boolean): View {
        val pane = UiKit.vBox(context, 14)
        if (showBackButton) {
            pane.addView(
                UiKit.outlineBtn(context, I18n.pick(lang, "← All Customers", "← সকল ক্রেতা"), minHeightDp = 42) {
                    selectedPhoneKey = ""
                    onDataChanged()
                },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = context.dp(10)
                }
            )
        }

        val hero = UiKit.heroCard(context, 16, 12)
        val top = UiKit.hBox(context)
        val tCol = UiKit.vBox(context)
        tCol.addView(UiKit.text(context, c.name, 19f, Color.WHITE, bold = true, lang = lang))
        tCol.addView(UiKit.text(context, c.displayPhone, 12.5f, UiColors.GOLD, mono = true))
        top.addView(tCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        top.addView(UiKit.softBtn(context, I18n.pick(lang, "Edit", "সম্পাদনা"), UiColors.NAVY_SURFACE, Color.WHITE, minHeightDp = 40) {
            showEditCustomerDialog(c, lang)
        })
        hero.addView(top)

        if (c.address.isNotEmpty() || c.notes.isNotEmpty()) {
            hero.addSpace(context, 6)
            if (c.address.isNotEmpty()) hero.addView(UiKit.text(context, c.address, 11.5f, Color.parseColor("#CBD5E1"), lang = lang))
            if (c.notes.isNotEmpty()) hero.addView(UiKit.text(context, c.notes, 11f, Color.parseColor("#94A3B8"), lang = lang))
        }

        hero.addSpace(context, 10)
        val kpi = UiKit.hBox(context)
        listOf(
            Triple(I18n.pick(lang, "Total Spent", "মোট খরচ"), FormatUtil.formatCompact(c.totalSpent), Color.parseColor("#6EE7B7")),
            Triple(I18n.pick(lang, "Visits", "ভিজিট"), "${c.visitCount}", Color.WHITE),
            Triple(I18n.pick(lang, "Due (Baki)", "বাকি"), FormatUtil.formatCompact(c.outstandingDue), Color.parseColor("#FDBA74"))
        ).forEachIndexed { idx, (lbl, valStr, col) ->
            val box = UiKit.vBox(context).apply { gravity = Gravity.CENTER }
            box.addView(UiKit.text(context, valStr, 15f, col, bold = true, mono = true))
            box.addView(UiKit.text(context, lbl, 10f, Color.parseColor("#94A3B8"), lang = lang))
            kpi.addView(box, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        hero.addView(kpi)
        pane.addView(hero)

        if (c.creditLimit > 0 && c.outstandingDue >= c.creditLimit) {
            val warn = UiKit.card(context, 10, UiColors.RED_BG, UiColors.RED, 12, 10)
            warn.addView(UiKit.text(context, I18n.pick(lang, "Credit limit reached (${FormatUtil.formatBDT(c.creditLimit)})", "বাকির সীমা অতিক্রম করেছে (${FormatUtil.formatBDT(c.creditLimit)})"), 12f, UiColors.RED, bold = true, lang = lang))
            pane.addView(warn)
        }

        // Action row: Call, WhatsApp, View Dues
        val actions = UiKit.hBox(context)
        actions.addView(
            UiKit.navyBtn(context, I18n.pick(lang, "Call", "কল")) {
                try {
                    context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${c.key}")))
                } catch (_: Throwable) {}
            },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = context.dp(6) }
        )
        actions.addView(
            UiKit.goldBtn(context, "WhatsApp") {
                val msg = if (c.outstandingDue > 0) {
                    "Assalamu Alaikum ${c.name}, reminder from Asfi Telecom: your current due balance is ${FormatUtil.formatBDT(c.outstandingDue)}."
                } else {
                    "Assalamu Alaikum ${c.name}, thank you for visiting Asfi Telecom!"
                }
                UiKit.shareWhatsApp(context, c.key, msg)
            },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = context.dp(6) }
        )
        if (c.outstandingDue > 0) {
            actions.addView(
                UiKit.outlineBtn(context, I18n.pick(lang, "Dues", "বাকি")) {
                    onOpenDuesForPhone(c.key)
                },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            )
        }
        pane.addView(actions)
        pane.addSpace(context, 12)

        // Merged Timeline Filters
        pane.addView(UiKit.sectionTitle(context, I18n.pick(lang, "Merged History", "সম্মিলিত ইতিহাস"), lang))
        pane.addSpace(context, 6)
        val tFilter = UiKit.hBox(context)
        listOf(
            "all" to I18n.pick(lang, "All", "সব"),
            "sale" to I18n.pick(lang, "Sales", "বিক্রয়"),
            "due" to I18n.pick(lang, "Dues", "বাকি"),
            "repair" to I18n.pick(lang, "Repairs", "সার্ভিসিং")
        ).forEachIndexed { idx, (id, lbl) ->
            tFilter.addView(
                UiKit.chip(context, lbl, timelineFilter == id) { timelineFilter = id; onDataChanged() },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    if (idx > 0) leftMargin = context.dp(6)
                }
            )
        }
        pane.addView(tFilter)
        pane.addSpace(context, 8)

        val entries = c.timeline.filter { timelineFilter == "all" || it.kind == timelineFilter }
        if (entries.isEmpty()) {
            pane.addView(UiKit.emptyState(context, I18n.pick(lang, "No entries in this filter.", "এই তালিকায় কোনো তথ্য নেই।"), lang))
        } else {
            entries.forEach { e ->
                val ec = UiKit.card(context, 11, UiColors.WHITE, UiColors.BORDER, 12, 7)
                val row = UiKit.hBox(context)
                val left = UiKit.vBox(context)
                left.addView(UiKit.text(context, e.title, 13f, UiColors.NAVY, bold = true, lang = lang, maxLines = 1))
                left.addView(UiKit.text(context, "${e.dateIso} · ${e.subtitle}", 11f, UiColors.TEXT_MUTED, mono = true, maxLines = 2))
                row.addView(left, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = context.dp(8) })
                val right = UiKit.vBox(context).apply { gravity = Gravity.END }
                right.addView(UiKit.badge(context, e.badgeText, e.badgeBg, e.badgeFg))
                if (e.amount > 0) {
                    right.addSpace(context, 3)
                    right.addView(UiKit.text(context, FormatUtil.formatBDT(e.amount), 12f, UiColors.TEXT_PRIMARY, bold = true, mono = true))
                }
                row.addView(right)
                ec.addView(row)
                pane.addView(ec)
            }
        }
        return pane
    }

    private fun showEditCustomerDialog(existing: MergedCustomer?, lang: String) {
        val box = UiKit.vBox(context, 2)
        val nameEt = UiKit.input(context, I18n.pick(lang, "Customer Name *", "ক্রেতার নাম *"), existing?.name ?: "")
        val phoneEt = UiKit.input(context, "017XX-XXXXXX", existing?.key ?: "", InputType.TYPE_CLASS_PHONE, mono = true).apply {
            isEnabled = existing == null
        }
        val addrEt = UiKit.input(context, I18n.pick(lang, "Address (optional)", "ঠিকানা"), existing?.address ?: "")
        val notesEt = UiKit.input(context, I18n.pick(lang, "Notes", "নোট"), existing?.notes ?: "")
        val limitEt = UiKit.input(context, "0", if ((existing?.creditLimit ?: 0.0) > 0) existing!!.creditLimit.toInt().toString() else "", InputType.TYPE_CLASS_NUMBER, mono = true)

        box.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Name *", "নাম *"), lang)); box.addView(nameEt)
        box.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Phone *", "ফোন *"), lang)); box.addView(phoneEt)
        box.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Address", "ঠিকানা"), lang)); box.addView(addrEt)
        box.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Notes", "নোট"), lang)); box.addView(notesEt)
        box.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Due Alert Limit (৳)", "বাকি সীমা (৳)"), lang)); box.addView(limitEt)

        UiKit.showThemedDialog(
            context = activityOrContext(),
            title = if (existing == null) I18n.pick(lang, "Add Customer", "নতুন ক্রেতা") else I18n.pick(lang, "Edit Customer", "ক্রেতা সম্পাদনা"),
            bodyView = box,
            positiveLabel = I18n.pick(lang, "Save", "সেভ"),
            negativeLabel = I18n.pick(lang, "Cancel", "বাতিল"),
            lang = lang,
            onPositive = {
                val nm = FormatUtil.clampString(nameEt.text.toString(), 100)
                val normPhone = PhoneUtil.normalizePhone(phoneEt.text.toString())
                if (nm.isEmpty() || normPhone.length < 6) {
                    UiKit.toast(context, I18n.pick(lang, "Enter valid name and phone number", "সঠিক নাম ও ফোন নম্বর দিন"))
                    return@showThemedDialog
                }
                val record = CustomerRecord(
                    id = PhoneUtil.customerDocId(normPhone),
                    displayName = nm,
                    phone = normPhone,
                    address = FormatUtil.clampString(addrEt.text.toString(), 200),
                    notes = FormatUtil.clampString(notesEt.text.toString(), 300),
                    creditLimit = FormatUtil.clampPositive(FormatUtil.parseDouble(limitEt.text.toString())),
                    updatedAtIso = FormatUtil.nowIsoTimestamp()
                )
                db.saveCustomer(record)
                selectedPhoneKey = normPhone
                UiKit.toast(context, I18n.pick(lang, "Customer saved!", "ক্রেতা সংরক্ষিত!"))
                onDataChanged()
            }
        )
    }

    private fun activityOrContext(): Context = context

    private fun buildMergedCustomers(): List<MergedCustomer> {
        val savedProfiles = db.getCustomers().associateBy { PhoneUtil.normalizePhone(it.phone) }
        val names = HashMap<String, String>()
        val spent = HashMap<String, Double>()
        val visits = HashMap<String, Int>()
        val dueSum = HashMap<String, Double>()
        val repairActive = HashMap<String, Int>()
        val lastDate = HashMap<String, String>()
        val timelines = HashMap<String, ArrayList<TimelineEntry>>()

        fun touch(key: String, name: String, date: String) {
            if (name.isNotBlank() && names[key].isNullOrBlank()) names[key] = name.trim()
            val cur = lastDate[key] ?: ""
            if (date > cur) lastDate[key] = date
            if (key !in timelines) timelines[key] = ArrayList()
        }

        // Seed explicit saved customer profiles first
        for ((key, p) in savedProfiles) {
            if (key.isEmpty()) continue
            names[key] = p.displayName
            touch(key, p.displayName, p.updatedAtIso.take(10))
        }

        // Merge Sales / Income Transactions
        for (tx in db.getTransactions()) {
            val key = PhoneUtil.normalizePhone(tx.phone)
            if (!PhoneUtil.isMeaningfulPhone(key)) continue
            touch(key, tx.customerName, tx.occurredAt)
            if (tx.type != "expense") {
                spent[key] = (spent[key] ?: 0.0) + tx.amount
                visits[key] = (visits[key] ?: 0) + 1
            }
            timelines[key]?.add(
                TimelineEntry(
                    kind = if (tx.type == "due_collection") "due" else "sale",
                    title = tx.title.ifBlank { I18n.txTypeLabel(tx.type, prefs.lang) },
                    subtitle = tx.paymentMethod.uppercase(),
                    amount = tx.amount,
                    dateIso = tx.occurredAt,
                    badgeText = if (tx.type == "due_collection") "PAID" else "SALE",
                    badgeBg = UiColors.EMERALD_SOFT,
                    badgeFg = UiColors.EMERALD
                )
            )
        }

        // Merge Dues
        for (d in db.getDues()) {
            val key = PhoneUtil.normalizePhone(d.phone)
            if (!PhoneUtil.isMeaningfulPhone(key)) continue
            touch(key, d.customerName, d.updatedAtIso.take(10))
            dueSum[key] = (dueSum[key] ?: 0.0) + d.dueAmount
            timelines[key]?.add(
                TimelineEntry(
                    kind = "due",
                    title = d.description.ifBlank { "Due Account" },
                    subtitle = "Paid ${FormatUtil.formatBDT(d.paidAmount)} / ${FormatUtil.formatBDT(d.totalAmount)}",
                    amount = d.dueAmount,
                    dateIso = d.updatedAtIso.take(10),
                    badgeText = d.status.uppercase(),
                    badgeBg = if (d.status == "settled") UiColors.EMERALD_SOFT else UiColors.ORANGE_SOFT,
                    badgeFg = if (d.status == "settled") UiColors.EMERALD else UiColors.ORANGE
                )
            )
        }

        // Merge Repairs
        for (r in db.getRepairs()) {
            val key = PhoneUtil.normalizePhone(r.phone)
            if (!PhoneUtil.isMeaningfulPhone(key)) continue
            touch(key, r.customerName, r.updatedAtIso.take(10))
            visits[key] = (visits[key] ?: 0) + 1
            if (r.status != "completed" && r.status != "cancelled") {
                repairActive[key] = (repairActive[key] ?: 0) + 1
            }
            timelines[key]?.add(
                TimelineEntry(
                    kind = "repair",
                    title = "${r.deviceModel} (${r.ticketCode})",
                    subtitle = r.issueNotes.ifBlank { r.issueCategory },
                    amount = if (r.finalCost > 0) r.finalCost else r.estimatedCost,
                    dateIso = r.updatedAtIso.take(10),
                    badgeText = r.status.uppercase(),
                    badgeBg = UiColors.BLUE_SOFT,
                    badgeFg = UiColors.BLUE
                )
            )
        }

        // Merge Online Orders
        for (o in db.getOrders()) {
            val key = PhoneUtil.normalizePhone(o.phone)
            if (!PhoneUtil.isMeaningfulPhone(key)) continue
            touch(key, o.customerName, o.createdAtIso.take(10))
            visits[key] = (visits[key] ?: 0) + 1
            timelines[key]?.add(
                TimelineEntry(
                    kind = "sale",
                    title = "Order ${o.orderCode}",
                    subtitle = o.itemsSummary.take(40),
                    amount = o.totalAmount,
                    dateIso = o.createdAtIso.take(10),
                    badgeText = o.status.uppercase(),
                    badgeBg = UiColors.NAVY_SOFT,
                    badgeFg = UiColors.NAVY
                )
            )
        }

        return timelines.keys.map { key ->
            val profile = savedProfiles[key]
            val entries = (timelines[key] ?: ArrayList()).sortedByDescending { it.dateIso }
            MergedCustomer(
                key = key,
                displayPhone = PhoneUtil.formatDisplay(key),
                name = profile?.displayName?.ifBlank { null } ?: names[key]?.ifBlank { null } ?: PhoneUtil.formatDisplay(key),
                totalSpent = spent[key] ?: 0.0,
                visitCount = visits[key] ?: 0,
                outstandingDue = dueSum[key] ?: 0.0,
                activeRepairs = repairActive[key] ?: 0,
                lastDate = lastDate[key] ?: "",
                address = profile?.address ?: "",
                notes = profile?.notes ?: "",
                creditLimit = profile?.creditLimit ?: 0.0,
                timeline = entries
            )
        }.sortedWith(compareByDescending<MergedCustomer> { it.outstandingDue > 0 }.thenByDescending { it.totalSpent }.thenByDescending { it.visitCount })
    }
}
