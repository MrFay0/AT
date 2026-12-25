package com.asfi.telecom.admin.ui

import android.app.Activity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import com.asfi.telecom.admin.data.AsfiDbHelper
import com.asfi.telecom.admin.data.SessionPrefs
import com.asfi.telecom.admin.net.AutoSyncManager
import com.asfi.telecom.admin.util.I18n
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Clean, zero-config Asfi Telecom Cloud Sync status dialog.
 * Strictly connected to Asfi Telecom's built-in database — no login/config clutter.
 */
object CloudSyncDialog {
    fun show(
        activity: Activity,
        prefs: SessionPrefs,
        db: AsfiDbHelper,
        autoSync: AutoSyncManager,
        onDone: () -> Unit
    ) {
        val lang = prefs.lang
        val box = UiKit.vBox(activity, 2)

        val statusCard = UiKit.vBox(activity, 12).apply {
            setCompatBackground(roundedBg(activity, UiColors.MUTED_BG, UiColors.BORDER, 1, 14))
        }
        statusCard.addView(
            UiKit.text(
                activity,
                I18n.pick(lang, "Asfi Telecom Cloud Sync", "আসফি টেলিকম ক্লাউড সিঙ্ক"),
                13.5f,
                UiColors.NAVY,
                bold = true,
                lang = lang
            )
        )
        val pending = db.pendingSyncCount()
        val lastStr = if (prefs.lastSyncMs > 0L) {
            SimpleDateFormat("MMM d, hh:mm a", Locale.US).format(Date(prefs.lastSyncMs))
        } else I18n.pick(lang, "Never", "কখনো না")
        statusCard.addSpace(activity, 4)
        statusCard.addView(
            UiKit.text(
                activity,
                I18n.pick(lang, "Last sync: $lastStr · $pending queued", "সর্বশেষ সিঙ্ক: $lastStr · $pending বাকি"),
                11.5f,
                UiColors.TEXT_MUTED,
                mono = true
            )
        )
        if (prefs.lastSyncError.isNotEmpty()) {
            statusCard.addSpace(activity, 4)
            statusCard.addView(UiKit.text(activity, prefs.lastSyncError, 11f, UiColors.RED))
        }
        box.addView(statusCard)
        box.addSpace(activity, 10)

        val resultTv = UiKit.text(activity, "", 12f, UiColors.EMERALD, bold = true).apply {
            visibility = View.GONE
        }
        box.addView(resultTv)

        box.addView(
            UiKit.goldBtn(activity, I18n.pick(lang, "Sync Now (Latest Wins)", "এখনই সিঙ্ক করুন")) {
                resultTv.visibility = View.VISIBLE
                resultTv.setTextColor(UiColors.TEXT_MUTED)
                resultTv.text = I18n.pick(lang, "Syncing...", "সিঙ্ক হচ্ছে...")
                autoSync.syncNow(pull = true, push = true) { res ->
                    resultTv.setTextColor(if (res.success) UiColors.EMERALD else UiColors.RED)
                    resultTv.text = res.message
                    onDone()
                }
            },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        box.addSpace(activity, 8)
        box.addView(
            UiKit.text(
                activity,
                I18n.pick(
                    lang,
                    "Changes save offline instantly and auto-sync when online. Newer updates automatically win across phones.",
                    "সব তথ্য অফলাইনে সাথে সাথে সেভ হয় এবং ইন্টারনেট থাকলে স্বয়ংক্রিয়ভাবে সিঙ্ক হয়।"
                ),
                11.5f,
                UiColors.TEXT_MUTED,
                lang = lang
            )
        )

        val scroll = ScrollView(activity).apply { addView(box) }
        UiKit.showThemedDialog(
            context = activity,
            title = I18n.pick(lang, "Cloud Sync", "ক্লাউড সিঙ্ক"),
            bodyView = scroll,
            positiveLabel = I18n.pick(lang, "Done", "সম্পন্ন"),
            lang = lang
        )
    }
}
