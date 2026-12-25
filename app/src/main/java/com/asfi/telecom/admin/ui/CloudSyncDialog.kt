package com.asfi.telecom.admin.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import com.asfi.telecom.admin.BuildConfig
import com.asfi.telecom.admin.data.AsfiDbHelper
import com.asfi.telecom.admin.data.SessionPrefs
import com.asfi.telecom.admin.net.AutoSyncManager
import com.asfi.telecom.admin.util.I18n
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Clean, zero-config Asfi Telecom Always-Online Cloud Sync dialog.
 * Strictly points to Asfi Telecom's built-in database — no DB config fields or password forms.
 * Once a one-time session token is connected, it silently refreshes in the background and stays online.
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
        val accessMode = if (prefs.isCloudSignedIn) {
            val emailLabel = prefs.userEmail.ifEmpty { BuildConfig.BOOTSTRAPPED_OWNER_EMAIL }
            I18n.pick(lang, "Always Online · Connected ($emailLabel)", "সবসময় অনলাইন · সংযুক্ত ($emailLabel)")
        } else {
            I18n.pick(lang, "Catalog Online · Writes stay local until connected", "ক্যাটালগ অনলাইন · সংযোগ না হলে লেখা অফলাইনে থাকে")
        }
        statusCard.addSpace(activity, 4)
        statusCard.addView(
            UiKit.text(
                activity,
                accessMode,
                11.5f,
                if (prefs.isCloudSignedIn) UiColors.EMERALD else UiColors.GOLD_FG,
                bold = prefs.isCloudSignedIn,
                lang = lang
            )
        )
        if (prefs.isCloudSignedIn) {
            statusCard.addSpace(activity, 3)
            statusCard.addView(
                UiKit.text(
                    activity,
                    I18n.pick(
                        lang,
                        "Auto-sync active: pushes on every edit, refreshes every 30s, retries when internet returns.",
                        "অটো-সিঙ্ক চালু: প্রতিটি পরিবর্তনে আপলোড ও প্রতি ৩০ সেকেন্ডে রিফ্রেশ হয়।"
                    ),
                    10.5f,
                    UiColors.TEXT_MUTED,
                    lang = lang
                )
            )
        }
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
            UiKit.goldBtn(
                activity,
                if (prefs.isCloudSignedIn) {
                    I18n.pick(lang, "Sync Now (Latest Wins)", "এখনই সিঙ্ক করুন")
                } else {
                    I18n.pick(lang, "Refresh Public Catalog", "ক্যাটালগ রিফ্রেশ করুন")
                }
            ) {
                resultTv.visibility = View.VISIBLE
                resultTv.setTextColor(UiColors.TEXT_MUTED)
                resultTv.text = I18n.pick(lang, "Syncing...", "সিঙ্ক হচ্ছে...")
                autoSync.syncNow(pull = true, push = prefs.isCloudSignedIn) { res ->
                    resultTv.setTextColor(if (res.success) UiColors.EMERALD else UiColors.RED)
                    resultTv.text = res.message
                    onDone()
                }
            },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )

        if (!prefs.isCloudSignedIn) {
            box.addSpace(activity, 14)
            val connectCard = UiKit.vBox(activity, 12).apply {
                setCompatBackground(roundedBg(activity, UiColors.WHITE, UiColors.BORDER, 1, 14))
            }
            connectCard.addView(
                UiKit.text(
                    activity,
                    I18n.pick(lang, "Initial Setup: Persistent Refresh Token", "প্রাথমিক সেটআপ: স্থায়ী রিফ্রেশ টোকেন"),
                    13f,
                    UiColors.NAVY,
                    bold = true,
                    lang = lang
                )
            )
            connectCard.addSpace(activity, 4)
            connectCard.addView(
                UiKit.text(
                    activity,
                    I18n.pick(
                        lang,
                        "Paste your Firebase Refresh Token once during initial setup. It stays saved on this phone and keeps syncing online until you uninstall the app or tap Disconnect. (Avoid 1-hour ID tokens starting with 'eyJ'.)",
                        "প্রাথমিক সেটআপে একবার Firebase Refresh Token দিন। অ্যাপ আনইনস্টল বা ডিসকানেক্ট না করা পর্যন্ত এটি সবসময় অনলাইনে সিঙ্ক করবে।"
                    ),
                    11f,
                    UiColors.TEXT_MUTED,
                    lang = lang
                )
            )
            connectCard.addSpace(activity, 8)
            connectCard.addView(
                UiKit.outlineBtn(activity, I18n.pick(lang, "Open Asfi Telecom Website", "ওয়েবসাইট খুলুন")) {
                    try {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(BuildConfig.WEB_APP_URL))
                        activity.startActivity(intent)
                    } catch (_: Exception) {
                        resultTv.visibility = View.VISIBLE
                        resultTv.setTextColor(UiColors.RED)
                        resultTv.text = I18n.pick(lang, "No browser app found.", "ব্রাউজার পাওয়া যায়নি।")
                    }
                },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            )
            connectCard.addSpace(activity, 8)
            val tokenInput = UiKit.input(
                activity,
                I18n.pick(lang, "Paste Firebase Refresh Token", "Firebase রিফ্রেশ টোকেন পেস্ট করুন"),
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            )
            connectCard.addView(tokenInput)
            connectCard.addSpace(activity, 8)
            connectCard.addView(
                UiKit.navyBtn(activity, I18n.pick(lang, "Connect & Stay Online", "সংযোগ করুন ও অনলাইনে থাকুন")) {
                    val tok = tokenInput.text.toString().trim()
                    if (tok.isEmpty()) {
                        resultTv.visibility = View.VISIBLE
                        resultTv.setTextColor(UiColors.RED)
                        resultTv.text = I18n.pick(lang, "Paste a session token first.", "প্রথমে টোকেন পেস্ট করুন।")
                        return@navyBtn
                    }
                    resultTv.visibility = View.VISIBLE
                    resultTv.setTextColor(UiColors.TEXT_MUTED)
                    resultTv.text = I18n.pick(lang, "Connecting...", "সংযোগ হচ্ছে...")
                    autoSync.connectWithTokenAsync(tok) { res ->
                        resultTv.setTextColor(if (res.success) UiColors.EMERALD else UiColors.RED)
                        resultTv.text = res.message
                        if (res.success) {
                            tokenInput.setText("")
                            onDone()
                        }
                    }
                },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            )
            box.addView(connectCard)
        } else {
            box.addSpace(activity, 10)
            box.addView(
                UiKit.outlineBtn(activity, I18n.pick(lang, "Disconnect Cloud Session", "ক্লাউড সংযোগ বিচ্ছিন্ন করুন"), UiColors.RED) {
                    UiKit.showThemedDialog(
                        context = activity,
                        title = I18n.pick(lang, "Disconnect Cloud Sync?", "সংযোগ বিচ্ছিন্ন করবেন?"),
                        message = I18n.pick(
                            lang,
                            "Local data stays safe on this phone, but new edits won't upload until reconnected.",
                            "ফোনের লোকাল ডেটা নিরাপদ থাকবে, তবে পুনরায় সংযোগ না করা পর্যন্ত নতুন লেখা আপলোড হবে না।"
                        ),
                        positiveLabel = I18n.pick(lang, "Disconnect", "বিচ্ছিন্ন করুন"),
                        negativeLabel = I18n.pick(lang, "Cancel", "বাতিল"),
                        lang = lang,
                        onPositive = {
                            prefs.clearSession()
                            prefs.lastSyncError = ""
                            resultTv.visibility = View.VISIBLE
                            resultTv.setTextColor(UiColors.TEXT_MUTED)
                            resultTv.text = I18n.pick(lang, "Disconnected — catalog remains online.", "সংযোগ বিচ্ছিন্ন হয়েছে।")
                            onDone()
                        }
                    )
                },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            )
        }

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
