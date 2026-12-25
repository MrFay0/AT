package com.asfi.telecom.admin.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import com.asfi.telecom.admin.BuildConfig
import com.asfi.telecom.admin.data.AsfiDbHelper
import com.asfi.telecom.admin.data.SessionPrefs
import com.asfi.telecom.admin.net.ApkFileProvider
import com.asfi.telecom.admin.util.I18n
import com.asfi.telecom.admin.util.PinManager
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Clean Settings & Security hub:
 * - Theme switcher (Light / Dark / System)
 * - Default PIN (8090) management + optional separate Shop Owner PIN
 * - Auto-lock timeout & instant Lock button
 * - Full JSON Backup & Restore (Merge latest-wins or Replace All)
 * - App Update checker & Reset Data (Master only)
 */
class SettingsScreen(
    private val activity: Activity,
    private val db: AsfiDbHelper,
    private val prefs: SessionPrefs,
    private val onThemeChanged: () -> Unit,
    private val onLockNow: () -> Unit,
    private val onDataChanged: () -> Unit
) {
    fun build(): View {
        val lang = prefs.lang
        val root = UiKit.vBox(activity, 14)

        val head = UiKit.hBox(activity)
        val titleCol = UiKit.vBox(activity)
        titleCol.addView(UiKit.text(activity, I18n.pick(lang, "Settings & Security", "সেটিংস ও নিরাপত্তা"), 20f, UiColors.NAVY, bold = true, lang = lang))
        val roleLbl = if (prefs.isMasterMode) {
            I18n.pick(lang, "Unlocked: Master (Full Control)", "আনলক: মাস্টার (পূর্ণ নিয়ন্ত্রণ)")
        } else {
            I18n.pick(lang, "Unlocked: Shop Owner", "আনলক: শপ ওনার")
        }
        titleCol.addView(UiKit.text(activity, roleLbl, 11.5f, UiColors.TEXT_MUTED, lang = lang))
        head.addView(titleCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        head.addView(UiKit.outlineBtn(activity, I18n.pick(lang, "Lock", "লক"), minHeightDp = 42) { onLockNow() })
        root.addView(head)
        root.addSpace(activity, 12)

        // 1. Appearance (Light / Dark / System)
        val themeCard = UiKit.card(activity, 14)
        themeCard.addView(UiKit.text(activity, I18n.pick(lang, "Appearance", "থিম ও মোড"), 14f, UiColors.NAVY, bold = true, lang = lang))
        themeCard.addSpace(activity, 8)
        val tRow = UiKit.hBox(activity)
        val modes = listOf(
            "light" to I18n.pick(lang, "Light", "লাইট"),
            "dark" to I18n.pick(lang, "Dark", "ডার্ক"),
            "system" to I18n.pick(lang, "Auto", "অটো")
        )
        modes.forEachIndexed { idx, (id, lbl) ->
            tRow.addView(
                UiKit.chip(activity, lbl, prefs.themeMode == id) {
                    prefs.themeMode = id
                    UiColors.applyTheme(UiColors.resolveDarkMode(activity, id))
                    onThemeChanged()
                },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx > 0) leftMargin = activity.dp(6)
                }
            )
        }
        themeCard.addView(tRow)
        root.addView(themeCard)

        // 2. PIN Lock Management
        val pinCard = UiKit.card(activity, 14)
        pinCard.addView(UiKit.text(activity, I18n.pick(lang, "PIN Lock Security", "পিন লক নিরাপত্তা"), 14f, UiColors.NAVY, bold = true, lang = lang))
        pinCard.addSpace(activity, 4)
        pinCard.addView(
            UiKit.text(
                activity,
                I18n.pick(
                    lang,
                    "Default PIN is 8090. Change it here to protect your shop data.",
                    "ডিফল্ট পিন 8090। এখান থেকে আপনার পিন পরিবর্তন করতে পারবেন।"
                ),
                11.5f,
                UiColors.TEXT_MUTED,
                lang = lang
            )
        )
        pinCard.addSpace(activity, 10)
        if (prefs.isMasterMode) {
            pinCard.addView(
                UiKit.goldBtn(activity, I18n.pick(lang, "Change Main (Master) PIN", "মূল (মাস্টার) পিন পরিবর্তন")) {
                    showChangePinDialog(isOwnerPin = true, lang = lang)
                },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            )
            pinCard.addSpace(activity, 8)
            val staffSet = prefs.staffPinHash.isNotEmpty()
            pinCard.addView(
                UiKit.outlineBtn(
                    activity,
                    if (staffSet) I18n.pick(lang, "Change Separate Shop PIN", "শপ পিন পরিবর্তন করুন")
                    else I18n.pick(lang, "Add Optional Shop Owner PIN", "আলাদা শপ পিন যোগ করুন")
                ) {
                    showChangePinDialog(isOwnerPin = false, lang = lang)
                },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            )
            if (staffSet) {
                pinCard.addSpace(activity, 6)
                pinCard.addView(
                    UiKit.text(activity, I18n.pick(lang, "Remove optional Shop PIN", "আলাদা শপ পিন সরান"), 11.5f, UiColors.RED, bold = true, lang = lang).apply {
                        setPadding(0, activity.dp(6), 0, activity.dp(4))
                        isClickable = true
                        setOnClickListener {
                            PinManager.clearStaffPin(prefs)
                            UiKit.toast(activity, I18n.pick(lang, "Optional Shop PIN removed", "শপ পিন মুছে ফেলা হয়েছে"))
                            onDataChanged()
                        }
                    }
                )
            }
            pinCard.addSpace(activity, 10)
            pinCard.addView(UiKit.text(activity, I18n.pick(lang, "Auto-lock after background:", "ব্যাকগ্রাউন্ডের পর অটো লক:"), 12f, UiColors.TEXT_SECONDARY, bold = true, lang = lang))
            pinCard.addSpace(activity, 6)
            val lockRow = UiKit.hBox(activity)
            listOf(0 to "Now", 1 to "1m", 2 to "2m", 5 to "5m", 15 to "15m").forEachIndexed { idx, (mins, lbl) ->
                lockRow.addView(
                    UiKit.chip(activity, lbl, prefs.autoLockMinutes == mins) {
                        prefs.autoLockMinutes = mins
                        onDataChanged()
                    },
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (idx > 0) leftMargin = activity.dp(4)
                    }
                )
            }
            pinCard.addView(lockRow)
        } else {
            pinCard.addView(UiKit.badge(activity, I18n.pick(lang, "Enter Master PIN to edit security settings", "সিকিউরিটি বদলাতে মাস্টার পিন দিন"), UiColors.GOLD_SOFT, UiColors.GOLD_FG))
        }
        root.addView(pinCard)

        // 3. Full Shop Backup & Restore (Master only)
        if (prefs.isMasterMode) {
            val backupCard = UiKit.card(activity, 14)
            backupCard.addView(UiKit.text(activity, I18n.pick(lang, "Backup & Restore", "ব্যাকআপ ও রিস্টোর"), 14f, UiColors.NAVY, bold = true, lang = lang))
            val lastBk = if (prefs.lastBackupMs > 0L) {
                SimpleDateFormat("MMM d, yyyy · hh:mm a", Locale.US).format(Date(prefs.lastBackupMs))
            } else I18n.pick(lang, "Not backed up yet", "এখনো ব্যাকআপ নেওয়া হয়নি")
            backupCard.addView(UiKit.text(activity, I18n.pick(lang, "Last backup: $lastBk", "সর্বশেষ ব্যাকআপ: $lastBk"), 11.5f, UiColors.TEXT_MUTED, mono = true))
            backupCard.addSpace(activity, 10)
            val bRow = UiKit.hBox(activity)
            bRow.addView(
                UiKit.navyBtn(activity, I18n.pick(lang, "Export JSON", "ব্যাকআপ নিন")) { exportBackup(lang) },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = activity.dp(8) }
            )
            bRow.addView(
                UiKit.outlineBtn(activity, I18n.pick(lang, "Restore", "রিস্টোর")) { showRestoreDialog(lang) },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            )
            backupCard.addView(bRow)
            root.addView(backupCard)
        }

        // 4. App Version & Updates
        val appCard = UiKit.card(activity, 14)
        appCard.addView(UiKit.text(activity, I18n.pick(lang, "App Updates", "অ্যাপ আপডেট"), 14f, UiColors.NAVY, bold = true, lang = lang))
        appCard.addView(UiKit.text(activity, "Asfi Telecom Admin v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})", 11.5f, UiColors.TEXT_MUTED, mono = true))
        appCard.addSpace(activity, 8)
        appCard.addView(
            UiKit.outlineBtn(activity, I18n.pick(lang, "Check for Updates", "আপডেট যাচাই করুন")) {
                UpdateDialog.checkInteractive(activity, prefs)
            },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        root.addView(appCard)

        return root
    }

    private fun showChangePinDialog(isOwnerPin: Boolean, lang: String) {
        val box = UiKit.vBox(activity, 2)
        val newPinEt = UiKit.input(activity, I18n.pick(lang, "New PIN (4–6 digits)", "নতুন পিন (৪–৬ সংখ্যা)"), "", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD, mono = true)
        val confirmEt = UiKit.input(activity, I18n.pick(lang, "Confirm new PIN", "পিন নিশ্চিত করুন"), "", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD, mono = true)
        box.addView(UiKit.fieldLabel(activity, I18n.pick(lang, "New PIN", "নতুন পিন"), lang))
        box.addView(newPinEt)
        box.addView(UiKit.fieldLabel(activity, I18n.pick(lang, "Confirm PIN", "আবার লিখুন"), lang))
        box.addView(confirmEt)

        UiKit.showThemedDialog(
            context = activity,
            title = if (isOwnerPin) I18n.pick(lang, "Change Main PIN", "মূল পিন পরিবর্তন") else I18n.pick(lang, "Set Shop Owner PIN", "শপ ওনার পিন সেট করুন"),
            bodyView = box,
            positiveLabel = I18n.pick(lang, "Save PIN", "পিন সেভ করুন"),
            negativeLabel = I18n.pick(lang, "Cancel", "বাতিল"),
            lang = lang,
            onPositive = {
                val p1 = newPinEt.text.toString().trim()
                val p2 = confirmEt.text.toString().trim()
                if (!PinManager.isValidPinFormat(p1)) {
                    UiKit.toast(activity, I18n.pick(lang, "Use 4 to 6 digits", "৪ থেকে ৬টি সংখ্যা দিন"))
                    return@showThemedDialog
                }
                if (p1 != p2) {
                    UiKit.toast(activity, I18n.pick(lang, "PINs did not match", "পিন মেলেনি"))
                    return@showThemedDialog
                }
                if (isOwnerPin) {
                    PinManager.setOwnerPin(prefs, p1)
                } else {
                    PinManager.setStaffPin(prefs, p1)
                }
                UiKit.toast(activity, I18n.pick(lang, "PIN updated!", "পিন পরিবর্তন সম্পন্ন!"))
                onDataChanged()
            }
        )
    }

    private fun exportBackup(lang: String) {
        try {
            val json = db.exportAllToBackupJson()
            val outFile = if (Build.VERSION.SDK_INT >= 24) {
                ApkFileProvider.getBackupJsonFile(activity)
            } else {
                val extDir = activity.externalCacheDir ?: activity.cacheDir
                val dir = File(extDir, "exports")
                if (!dir.exists()) dir.mkdirs()
                File(dir, ApkFileProvider.BACKUP_JSON_NAME)
            }
            FileOutputStream(outFile).use { it.write(json.toByteArray(Charsets.UTF_8)) }
            if (Build.VERSION.SDK_INT < 24) {
                try { outFile.setReadable(true, false) } catch (_: Exception) {}
            }
            prefs.lastBackupMs = System.currentTimeMillis()
            val uri = if (Build.VERSION.SDK_INT >= 24) {
                ApkFileProvider.getExportUri(ApkFileProvider.BACKUP_JSON_URI_PATH)
            } else Uri.fromFile(outFile)

            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/json"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Asfi Telecom Backup")
                if (Build.VERSION.SDK_INT >= 24) addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            activity.startActivity(Intent.createChooser(intent, I18n.pick(lang, "Save / Share Backup", "ব্যাকআপ সেভ/শেয়ার")))
            onDataChanged()
        } catch (e: Exception) {
            UiKit.toast(activity, "Backup failed: ${e.message}")
        }
    }

    private fun showRestoreDialog(lang: String) {
        val box = UiKit.vBox(activity, 2)
        box.addView(UiKit.text(activity, I18n.pick(lang, "Paste backup JSON text below, then choose Merge or Replace:", "ব্যাকআপ JSON পেস্ট করে Merge অথবা Replace বাছুন:"), 12f, UiColors.TEXT_MUTED, lang = lang))
        box.addSpace(activity, 6)
        val jsonEt = UiKit.input(activity, "{\"app\":\"AsfiTelecomAdmin\", ...}", "", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE, mono = true).apply {
            minLines = 4
            gravity = Gravity.TOP or Gravity.START
        }
        box.addView(jsonEt)
        val scroll = ScrollView(activity).apply { addView(box) }

        UiKit.showThemedDialog(
            context = activity,
            title = I18n.pick(lang, "Restore Backup", "ব্যাকআপ রিস্টোর"),
            bodyView = scroll,
            positiveLabel = I18n.pick(lang, "Merge (Safe)", "মার্জ (নিরাপদ)"),
            neutralLabel = I18n.pick(lang, "Replace All", "সব প্রতিস্থাপন"),
            negativeLabel = I18n.pick(lang, "Cancel", "বাতিল"),
            lang = lang,
            onPositive = {
                performRestore(jsonEt.text.toString(), replaceAll = false, lang = lang)
            },
            onNeutral = {
                performRestore(jsonEt.text.toString(), replaceAll = true, lang = lang)
            }
        )
    }

    private fun performRestore(raw: String, replaceAll: Boolean, lang: String) {
        if (raw.isBlank()) {
            UiKit.toast(activity, I18n.pick(lang, "Paste backup JSON first", "আগে JSON পেস্ট করুন"))
            return
        }
        try {
            val count = db.restoreFromBackupJson(raw.trim(), replaceAll)
            UiKit.toast(activity, I18n.pick(lang, "Restored $count records!", "$count টি তথ্য রিস্টোর হয়েছে!"))
            onDataChanged()
        } catch (e: Exception) {
            UiKit.toast(activity, "Restore error: ${e.message}")
        }
    }
}
