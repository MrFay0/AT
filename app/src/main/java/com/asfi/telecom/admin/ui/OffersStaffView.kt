package com.asfi.telecom.admin.ui

import android.app.AlertDialog
import android.content.Context
import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import com.asfi.telecom.admin.BuildConfig
import com.asfi.telecom.admin.data.AsfiDbHelper
import com.asfi.telecom.admin.data.SessionPrefs
import com.asfi.telecom.admin.model.Coupon
import com.asfi.telecom.admin.model.Deal
import com.asfi.telecom.admin.model.FormatUtil
import com.asfi.telecom.admin.model.PromoBanner
import com.asfi.telecom.admin.model.StaffInvite
import com.asfi.telecom.admin.util.I18n

class OffersDealsScreen(
    private val context: Context,
    private val db: AsfiDbHelper,
    private val prefs: SessionPrefs,
    private val onDataChanged: () -> Unit
) {
    private var subTab = "deals" // deals | banners | coupons

    fun build(): View {
        val lang = prefs.lang
        val root = UiKit.vBox(context, 14)

        root.addView(UiKit.text(context, I18n.pick(lang, "Offers & Deals", "অফার ও ডিল"), 19f, UiColors.NAVY, bold = true, lang = lang))
        root.addSpace(context, 10)
        val row = UiKit.hBox(context)
        listOf("deals" to I18n.pick(lang, "Deals", "ডিল"), "banners" to I18n.pick(lang, "Banners", "ব্যানার"), "coupons" to I18n.pick(lang, "Coupons", "কুপন")).forEachIndexed { idx, (id, lbl) ->
            row.addView(UiKit.chip(context, lbl, subTab == id) { subTab = id; onDataChanged() }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { if (idx > 0) leftMargin = context.dp(6) })
        }
        root.addView(row)
        root.addSpace(context, 12)

        when (subTab) {
            "deals" -> buildDeals(root, lang)
            "banners" -> buildBanners(root, lang)
            "coupons" -> buildCoupons(root, lang)
        }
        return root
    }

    private fun buildDeals(root: LinearLayout, lang: String) {
        val products = db.getProducts()
        root.addView(UiKit.goldBtn(context, I18n.pick(lang, "+ Add Flash Deal", "+ নতুন ডিল যোগ করুন")) {
            if (products.isEmpty()) { UiKit.toast(context, "Add products first"); return@goldBtn }
            val box = UiKit.vBox(context, 14)
            val titleEt = UiKit.input(context, "Deal Title *", "${products.first().nameEn} Flash Sale")
            val priceEt = UiKit.input(context, "Deal Price (৳)", (products.first().price * 0.85).toInt().toString(), InputType.TYPE_CLASS_NUMBER, mono = true)
            val hoursEt = UiKit.input(context, "Duration Hours", "48", InputType.TYPE_CLASS_NUMBER, mono = true)
            box.addView(titleEt); box.addSpace(context, 6); box.addView(priceEt); box.addSpace(context, 6); box.addView(hoursEt)
            AlertDialog.Builder(context)
                .setTitle(I18n.pick(lang, "New Flash Deal", "নতুন ফ্ল্যাশ ডিল"))
                .setView(box)
                .setPositiveButton(I18n.pick(lang, "Save", "সেভ")) { _, _ ->
                    val p = products.first()
                    val dp = FormatUtil.clampPositive(FormatUtil.parseDouble(priceEt.text.toString()))
                    val hrs = FormatUtil.parseInt(hoursEt.text.toString()).coerceIn(1, 720)
                    val pct = if (p.price > dp && p.price > 0) (((p.price - dp) / p.price) * 100.0) else 10.0
                    db.saveDeal(Deal(FormatUtil.generateDocId("deal"), FormatUtil.clampString(titleEt.text.toString(), 120).ifEmpty { p.nameEn }, p.nameBn, p.id, dp, p.price, pct, FormatUtil.futureIsoDateTime(hrs), "FLASH DEAL", "ফ্ল্যাশ ডিল"))
                    onDataChanged()
                }.setNegativeButton(I18n.pick(lang, "Cancel", "বাতিল"), null).show()
        })
        root.addSpace(context, 10)
        val deals = db.getDeals()
        if (deals.isEmpty()) { root.addView(UiKit.emptyState(context, I18n.pick(lang, "No flash deals yet.", "কোনো ডিল নেই।"), lang)); return }
        deals.forEach { d ->
            val c = UiKit.card(context, 12)
            val top = UiKit.hBox(context)
            top.addView(UiKit.text(context, if (lang == "bn") d.titleBn else d.titleEn, 13f, UiColors.NAVY, bold = true, lang = lang), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            top.addView(UiKit.badge(context, if (d.active) "ON" else "OFF", if (d.active) UiColors.EMERALD_SOFT else UiColors.MUTED_BG, if (d.active) UiColors.EMERALD else UiColors.TEXT_MUTED))
            c.addView(top)
            c.addView(UiKit.text(context, "${FormatUtil.formatBDT(d.dealPrice)} (was ${FormatUtil.formatBDT(d.originalPrice)}) · -${d.discountPercent.toInt()}%", 12f, UiColors.ORANGE, bold = true, mono = true))
            c.addSpace(context, 6)
            val br = UiKit.hBox(context)
            br.addView(UiKit.outlineBtn(context, if (d.active) "Disable" else "Enable") { db.saveDeal(d.copy(active = !d.active, updatedAtIso = FormatUtil.nowIsoTimestamp())); onDataChanged() }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = context.dp(6) })
            br.addView(UiKit.dangerBtn(context, "×") { UiKit.confirmDelete(context, lang, d.titleEn) { db.deleteDeal(d.id); onDataChanged() } })
            c.addView(br)
            root.addView(c)
        }
    }

    private fun buildBanners(root: LinearLayout, lang: String) {
        val banners = db.getBanners()
        if (banners.isEmpty()) { root.addView(UiKit.emptyState(context, I18n.pick(lang, "No promo banners.", "কোনো ব্যানার নেই।"), lang)); return }
        banners.forEach { b ->
            val c = UiKit.card(context, 12)
            val top = UiKit.hBox(context)
            top.addView(UiKit.text(context, if (lang == "bn") b.titleBn else b.titleEn, 13f, UiColors.NAVY, bold = true, lang = lang), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            top.addView(UiKit.badge(context, b.targetPage.uppercase(), UiColors.GOLD_SOFT, UiColors.NAVY))
            c.addView(top)
            c.addView(UiKit.text(context, if (lang == "bn") b.subtitleBn else b.subtitleEn, 12f, UiColors.TEXT_SECONDARY, lang = lang))
            c.addSpace(context, 6)
            val br = UiKit.hBox(context)
            br.addView(UiKit.outlineBtn(context, if (b.active) "Hide" else "Show") { db.saveBanner(b.copy(active = !b.active, updatedAtIso = FormatUtil.nowIsoTimestamp())); onDataChanged() }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = context.dp(6) })
            br.addView(UiKit.dangerBtn(context, "×") { UiKit.confirmDelete(context, lang, b.titleEn) { db.deleteBanner(b.id); onDataChanged() } })
            c.addView(br)
            root.addView(c)
        }
    }

    private fun buildCoupons(root: LinearLayout, lang: String) {
        root.addView(UiKit.goldBtn(context, I18n.pick(lang, "+ Add Coupon Code", "+ নতুন কুপন যোগ করুন")) {
            val box = UiKit.vBox(context, 14)
            val codeEt = UiKit.input(context, "CODE (e.g. ASFI15)", mono = true)
            val valEt = UiKit.input(context, "Discount Value (e.g. 15 or 100)", "10", InputType.TYPE_CLASS_NUMBER, mono = true)
            val minEt = UiKit.input(context, "Min Order (৳)", "500", InputType.TYPE_CLASS_NUMBER, mono = true)
            box.addView(codeEt); box.addSpace(context, 6); box.addView(valEt); box.addSpace(context, 6); box.addView(minEt)
            AlertDialog.Builder(context)
                .setTitle(I18n.pick(lang, "Add Coupon", "নতুন কুপন"))
                .setView(box)
                .setPositiveButton(I18n.pick(lang, "Save", "সেভ")) { _, _ ->
                    val code = codeEt.text.toString().trim().uppercase()
                    if (!FormatUtil.COUPON_REGEX.matches(code)) { UiKit.toast(context, "Invalid code (A-Z, 0-9, 3-24 chars)"); return@setPositiveButton }
                    val v = FormatUtil.clampPositive(FormatUtil.parseDouble(valEt.text.toString()))
                    val m = FormatUtil.clampPositive(FormatUtil.parseDouble(minEt.text.toString()))
                    db.saveCoupon(Coupon(code, code, "percent", v, m, 200.0, FormatUtil.futureIsoDate(30), "$v% off orders ${FormatUtil.formatBDT(m)}+", "$v% ছাড়"))
                    onDataChanged()
                }.setNegativeButton(I18n.pick(lang, "Cancel", "বাতিল"), null).show()
        })
        root.addSpace(context, 10)
        val coupons = db.getCoupons()
        if (coupons.isEmpty()) { root.addView(UiKit.emptyState(context, I18n.pick(lang, "No coupons yet.", "কোনো কুপন নেই।"), lang)); return }
        coupons.forEach { cp ->
            val c = UiKit.card(context, 12)
            val top = UiKit.hBox(context)
            top.addView(UiKit.text(context, cp.code, 15f, UiColors.NAVY, bold = true, mono = true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            top.addView(UiKit.badge(context, if (cp.active) "ACTIVE" else "PAUSED", if (cp.active) UiColors.EMERALD_SOFT else UiColors.MUTED_BG, if (cp.active) UiColors.EMERALD else UiColors.TEXT_MUTED))
            c.addView(top)
            c.addView(UiKit.text(context, if (lang == "bn") cp.descriptionBn else cp.descriptionEn, 12f, UiColors.TEXT_SECONDARY, lang = lang))
            c.addView(UiKit.text(context, "Min: ${FormatUtil.formatBDT(cp.minOrderAmount)} · Exp: ${cp.expiresAt}", 11f, UiColors.TEXT_MUTED, mono = true))
            c.addSpace(context, 6)
            val br = UiKit.hBox(context)
            br.addView(UiKit.outlineBtn(context, if (cp.active) "Pause" else "Activate") { db.saveCoupon(cp.copy(active = !cp.active, updatedAtIso = FormatUtil.nowIsoTimestamp())); onDataChanged() }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = context.dp(6) })
            br.addView(UiKit.dangerBtn(context, "×") { UiKit.confirmDelete(context, lang, cp.code) { db.deleteCoupon(cp.id); onDataChanged() } })
            c.addView(br)
            root.addView(c)
        }
    }
}

class StaffAccessScreen(
    private val context: Context,
    private val db: AsfiDbHelper,
    private val prefs: SessionPrefs,
    private val onDataChanged: () -> Unit
) {
    private var role = "staff"

    fun build(): View {
        val lang = prefs.lang
        val root = UiKit.vBox(context, 14)

        root.addView(UiKit.text(context, I18n.pick(lang, "Staff Access", "স্টাফ ও অ্যাক্সেস"), 19f, UiColors.NAVY, bold = true, lang = lang))
        root.addSpace(context, 8)

        val ownerCard = UiKit.card(context, 14, UiColors.NAVY, UiColors.NAVY)
        ownerCard.addView(UiKit.text(context, I18n.pick(lang, "Bootstrapped Shop Owner", "প্রধান মালিক অ্যাকাউন্ট"), 11f, UiColors.GOLD, bold = true, lang = lang))
        ownerCard.addView(UiKit.text(context, BuildConfig.BOOTSTRAPPED_OWNER_EMAIL, 14f, UiColors.WHITE, bold = true, mono = true))
        root.addView(ownerCard)

        val form = UiKit.card(context, 14)
        val emailEt = UiKit.input(context, "staff@gmail.com", "", InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, mono = true)
        val nameEt = UiKit.input(context, I18n.pick(lang, "Staff Display Name", "স্টাফের নাম"))
        form.addView(UiKit.fieldLabel(context, "Email *", lang)); form.addView(emailEt)
        form.addView(UiKit.fieldLabel(context, I18n.pick(lang, "Name *", "নাম *"), lang)); form.addView(nameEt)
        form.addSpace(context, 6)
        val rRow = UiKit.hBox(context)
        rRow.addView(UiKit.chip(context, "Staff", role == "staff") { role = "staff"; onDataChanged() })
        rRow.addHSpace(context, 8)
        rRow.addView(UiKit.chip(context, "Admin", role == "admin") { role = "admin"; onDataChanged() })
        form.addView(rRow)
        form.addSpace(context, 10)
        form.addView(UiKit.goldBtn(context, I18n.pick(lang, "Authorize Staff Email", "অনুমোদন দিন")) {
            val em = emailEt.text.toString().trim().lowercase()
            val nm = FormatUtil.clampString(nameEt.text.toString(), 100)
            if (!FormatUtil.EMAIL_REGEX.matches(em) || nm.isEmpty()) {
                UiKit.toast(context, "Enter valid email & name")
                return@goldBtn
            }
            db.saveStaffInvite(StaffInvite(em, em, nm, role, true))
            UiKit.toast(context, "Authorized $nm")
            onDataChanged()
        })
        root.addView(form)

        val staff = db.getStaffInvites()
        if (staff.isEmpty()) {
            root.addView(UiKit.emptyState(context, I18n.pick(lang, "No invited staff yet.", "কোনো স্টাফ যোগ করা হয়নি।"), lang))
        } else {
            staff.forEach { s ->
                val c = UiKit.card(context, 12)
                val top = UiKit.hBox(context)
                val left = UiKit.vBox(context)
                left.addView(UiKit.text(context, s.displayName, 14f, UiColors.NAVY, bold = true))
                left.addView(UiKit.text(context, "${s.email} · ${s.role.uppercase()}", 11f, UiColors.TEXT_MUTED, mono = true))
                top.addView(left, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                top.addView(UiKit.badge(context, if (s.active) "ACTIVE" else "REVOKED", if (s.active) UiColors.EMERALD_SOFT else UiColors.RED_SOFT, if (s.active) UiColors.EMERALD else UiColors.RED))
                c.addView(top)
                c.addSpace(context, 6)
                val br = UiKit.hBox(context)
                br.addView(UiKit.outlineBtn(context, if (s.active) "Disable" else "Enable") { db.saveStaffInvite(s.copy(active = !s.active, updatedAtIso = FormatUtil.nowIsoTimestamp())); onDataChanged() }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = context.dp(6) })
                br.addView(UiKit.dangerBtn(context, "×") { UiKit.confirmDelete(context, lang, s.displayName) { db.deleteStaffInvite(s.id); onDataChanged() } })
                c.addView(br)
                root.addView(c)
            }
        }
        return root
    }
}
