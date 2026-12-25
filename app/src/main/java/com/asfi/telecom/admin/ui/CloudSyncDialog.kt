package com.asfi.telecom.admin.ui

import android.app.Activity
import android.app.AlertDialog
import android.os.Build
import android.text.InputType
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import com.asfi.telecom.admin.BuildConfig
import com.asfi.telecom.admin.data.AsfiDbHelper
import com.asfi.telecom.admin.data.SessionPrefs
import com.asfi.telecom.admin.net.FirestoreRestClient

object CloudSyncDialog {
    fun show(
        activity: Activity,
        prefs: SessionPrefs,
        db: AsfiDbHelper,
        cloud: FirestoreRestClient,
        onDone: () -> Unit
    ) {
        val box = UiKit.vBox(activity, 16)
        val statusTv = UiKit.text(
            activity,
            buildString {
                appendLine("Project: ${BuildConfig.FIREBASE_PROJECT_ID}")
                appendLine("DB: ${BuildConfig.FIREBASE_DATABASE_ID.take(26)}…")
                appendLine("Android API: ${Build.VERSION.SDK_INT} (TLS 1.2 wrapper active)")
                appendLine("Pending offline writes: ${db.pendingSyncCount()}")
                append("Status: ${if (prefs.isCloudSignedIn) "Connected (${prefs.userEmail})" else "Offline-First SQLite Mode"}")
            },
            12f,
            UiColors.TEXT_SECONDARY,
            mono = true
        )
        box.addView(statusTv)
        box.addSpace(activity, 10)

        val resultTv = UiKit.text(activity, "", 12f, UiColors.EMERALD, bold = true)
        box.addView(resultTv)

        val runBg: (() -> FirestoreRestClient.SyncResult) -> Unit = { work ->
            resultTv.setTextColor(UiColors.TEXT_MUTED)
            resultTv.text = "Working over HTTPS..."
            Thread {
                val res = work()
                activity.runOnUiThread {
                    resultTv.setTextColor(if (res.success) UiColors.EMERALD else UiColors.RED)
                    resultTv.text = res.message
                    onDone()
                }
            }.start()
        }

        val syncRow = UiKit.hBox(activity)
        syncRow.addView(UiKit.goldBtn(activity, "Pull Cloud") { runBg { cloud.pullAll() } }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = activity.dp(6) })
        syncRow.addView(UiKit.navyBtn(activity, "Push Queue") { runBg { cloud.pushPending() } }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        box.addView(syncRow)
        box.addView(UiKit.divider(activity))

        if (prefs.isCloudSignedIn) {
            box.addView(UiKit.dangerBtn(activity, "Disconnect Cloud Account") {
                prefs.clearSession()
                resultTv.text = "Switched to Offline SQLite mode."
                onDone()
            })
        } else {
            box.addView(UiKit.text(activity, "Android 4.1.2 Cloud Sign-In", 13f, UiColors.NAVY, bold = true))
            box.addView(UiKit.text(activity, "Google Sign-In SDK requires Android 5.0+. Connect via Firebase Refresh/ID Token (from web session) or Email/Password:", 11f, UiColors.TEXT_MUTED))

            val tokenEt = UiKit.input(activity, "Paste Firebase Refresh or ID Token", "", mono = true)
            box.addView(tokenEt)
            box.addSpace(activity, 6)
            box.addView(UiKit.outlineBtn(activity, "Connect with Token") {
                runBg { cloud.signInWithToken(tokenEt.text.toString(), BuildConfig.BOOTSTRAPPED_OWNER_EMAIL) }
            })
            box.addSpace(activity, 8)
            val emailEt = UiKit.input(activity, "Email (if Password auth enabled)", "", InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, mono = true)
            val passEt = UiKit.input(activity, "Password", "", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
            box.addView(emailEt); box.addSpace(activity, 4); box.addView(passEt); box.addSpace(activity, 6)
            box.addView(UiKit.outlineBtn(activity, "Sign In (Email / Password)") {
                runBg { cloud.signInWithEmailPassword(emailEt.text.toString(), passEt.text.toString()) }
            })
        }

        val scroll = ScrollView(activity).apply { addView(box) }
        AlertDialog.Builder(activity)
            .setTitle("Cloud Sync & Account")
            .setView(scroll)
            .setPositiveButton("Done", null)
            .show()
    }
}
