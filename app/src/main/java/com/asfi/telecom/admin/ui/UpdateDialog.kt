package com.asfi.telecom.admin.ui

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import com.asfi.telecom.admin.BuildConfig
import com.asfi.telecom.admin.data.SessionPrefs
import com.asfi.telecom.admin.net.ApkFileProvider
import com.asfi.telecom.admin.net.AppUpdateChecker
import com.asfi.telecom.admin.util.I18n
import java.io.File
import java.util.concurrent.Executors

/**
 * Shows a clean in-app update prompt when a newer GitHub Release APK is available,
 * streams download progress, and launches the Android Package Installer safely
 * across Android 4.1.2 (API 16) through Android 16 (API 36).
 */
object UpdateDialog {

    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
            runnable.run()
        }.apply {
            isDaemon = true
            name = "asfi-update-check"
        }
    }
    private val mainHandler = Handler(Looper.getMainLooper())
    private const val AUTO_CHECK_COOLDOWN_MS = 60 * 60 * 1000L // 1 hour
    private const val LAUNCH_DEFER_MS = 1500L

    fun checkSilentlyOnLaunch(activity: Activity, prefs: SessionPrefs) {
        val now = System.currentTimeMillis()
        if (now - prefs.lastUpdateCheckMs < AUTO_CHECK_COOLDOWN_MS) return

        // Wait until first frame is drawn so app startup stays instantaneous
        activity.window?.decorView?.post {
            mainHandler.postDelayed({
                if (activity.isFinishing) return@postDelayed
                prefs.lastUpdateCheckMs = System.currentTimeMillis()
                executor.execute {
                    val result = AppUpdateChecker.checkLatestRelease(
                        cachedEtag = prefs.updateEtag,
                        cachedJson = prefs.cachedReleaseJson
                    ) { etag, json ->
                        prefs.updateEtag = etag
                        prefs.cachedReleaseJson = json
                    }
                    mainHandler.post {
                        if (activity.isFinishing) return@post
                        if (result is AppUpdateChecker.CheckResult.UpdateAvailable) {
                            val rel = result.release
                            if (rel.tagName != prefs.skippedUpdateTag) {
                                showUpdateAvailable(activity, prefs, rel)
                            }
                        }
                    }
                }
            }, LAUNCH_DEFER_MS)
        }
    }

    fun checkInteractive(activity: Activity, prefs: SessionPrefs) {
        val lang = prefs.lang
        val checkingDlg = UiKit.showThemedDialog(
            context = activity,
            title = I18n.pick(lang, "Checking for Updates", "আপডেট যাচাই হচ্ছে"),
            message = I18n.pick(lang, "Contacting GitHub Releases...", "GitHub Release চেক করা হচ্ছে..."),
            cancelable = true,
            lang = lang
        )

        executor.execute {
            val result = AppUpdateChecker.checkLatestRelease(
                cachedEtag = prefs.updateEtag,
                cachedJson = prefs.cachedReleaseJson
            ) { etag, json ->
                prefs.updateEtag = etag
                prefs.cachedReleaseJson = json
            }
            prefs.lastUpdateCheckMs = System.currentTimeMillis()
            mainHandler.post {
                try { if (checkingDlg.isShowing) checkingDlg.dismiss() } catch (_: Exception) {}
                if (activity.isFinishing) return@post
                when (result) {
                    is AppUpdateChecker.CheckResult.UpdateAvailable -> {
                        showUpdateAvailable(activity, prefs, result.release)
                    }
                    is AppUpdateChecker.CheckResult.UpToDate -> {
                        UiKit.showThemedDialog(
                            context = activity,
                            title = I18n.pick(lang, "You're Up to Date", "আপডেট করা আছে"),
                            message = I18n.pick(
                                lang,
                                "Current version v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE}) is the latest release.",
                                "বর্তমান ভার্সন v${BuildConfig.VERSION_NAME} সর্বশেষ আপডেট।"
                            ),
                            positiveLabel = I18n.pick(lang, "OK", "ঠিক আছে"),
                            lang = lang
                        )
                    }
                    is AppUpdateChecker.CheckResult.Error -> {
                        UiKit.showThemedDialog(
                            context = activity,
                            title = I18n.pick(lang, "Update Check Failed", "আপডেট চেক ব্যর্থ"),
                            message = I18n.pick(
                                lang,
                                "Could not check GitHub Releases (${result.message}).\n\nIf this keeps happening, check your internet or make sure the GitHub repository (${BuildConfig.GITHUB_REPO}) is Public.",
                                "GitHub এ সংযোগ করা যায়নি (${result.message})। ইন্টারনেট বা রিপোজিটরি সেটিংস যাচাই করুন।"
                            ),
                            positiveLabel = I18n.pick(lang, "Open GitHub", "GitHub খুলুন"),
                            negativeLabel = I18n.pick(lang, "Close", "বন্ধ"),
                            lang = lang,
                            onPositive = {
                                openUrl(activity, "https://github.com/${BuildConfig.GITHUB_REPO}/releases/latest")
                            }
                        )
                    }
                }
            }
        }
    }

    private fun showUpdateAvailable(activity: Activity, prefs: SessionPrefs, rel: AppUpdateChecker.ReleaseInfo) {
        val lang = prefs.lang
        val box = UiKit.vBox(activity, 4)

        val verRow = UiKit.hBox(activity)
        verRow.addView(UiKit.badge(activity, "v${BuildConfig.VERSION_NAME}", UiColors.SLATE_SOFT, UiColors.TEXT_SECONDARY, mono = true))
        verRow.addView(UiKit.text(activity, "  →  ", 13f, UiColors.TEXT_MUTED, bold = true))
        verRow.addView(UiKit.badge(activity, rel.tagName, UiColors.EMERALD_BG, UiColors.EMERALD, mono = true))
        val sizeStr = AppUpdateChecker.formatSizeMb(rel.apkSizeBytes)
        if (sizeStr.isNotEmpty()) {
            verRow.addHSpace(activity, 6)
            verRow.addView(UiKit.badge(activity, sizeStr, UiColors.GOLD_SOFT, UiColors.GOLD_FG, mono = true))
        }
        box.addView(verRow)

        if (rel.publishedAt.isNotEmpty()) {
            box.addSpace(activity, 6)
            box.addView(UiKit.text(activity, I18n.pick(lang, "Released: ${rel.publishedAt}", "প্রকাশিত: ${rel.publishedAt}"), 11f, UiColors.TEXT_MUTED, mono = true))
        }

        if (rel.notes.isNotEmpty()) {
            box.addSpace(activity, 10)
            val cleanNotes = rel.notes
                .replace("## ", "")
                .replace("**", "")
                .replace("`", "")
                .take(700)
            val notesCard = UiKit.vBox(activity, 10).apply {
                setCompatBackground(roundedBg(activity, UiColors.MUTED_BG, UiColors.BORDER, 1, 10))
                addView(UiKit.text(activity, cleanNotes, 12f, UiColors.TEXT_PRIMARY, lang = lang))
            }
            box.addView(ScrollView(activity).apply {
                addView(notesCard)
            })
        }

        val hasApk = rel.apkDownloadUrl.isNotEmpty()
        UiKit.showThemedDialog(
            context = activity,
            title = I18n.pick(lang, "New Update Available!", "নতুন আপডেট এসেছে!"),
            bodyView = box,
            positiveLabel = if (hasApk) I18n.pick(lang, "Update Now", "আপডেট করুন") else I18n.pick(lang, "Open Release", "রিলিজ খুলুন"),
            negativeLabel = I18n.pick(lang, "Later", "পরে"),
            neutralLabel = I18n.pick(lang, "Skip", "বাদ দিন"),
            lang = lang,
            onPositive = {
                if (hasApk) startDownloadAndInstall(activity, prefs, rel)
                else openUrl(activity, rel.releasePageUrl)
            },
            onNeutral = {
                prefs.skippedUpdateTag = rel.tagName
                UiKit.toast(activity, I18n.pick(lang, "Skipped ${rel.tagName}", "${rel.tagName} বাদ দেওয়া হয়েছে"))
            }
        )
    }

    private fun startDownloadAndInstall(activity: Activity, prefs: SessionPrefs, rel: AppUpdateChecker.ReleaseInfo) {
        val lang = prefs.lang
        val box = UiKit.vBox(activity, 16)
        val statusTv = UiKit.text(activity, I18n.pick(lang, "Starting download...", "ডাউনলোড শুরু হচ্ছে..."), 13f, UiColors.NAVY, bold = true, lang = lang)
        val detailTv = UiKit.text(activity, rel.apkFileName.ifEmpty { rel.tagName }, 11.5f, UiColors.TEXT_MUTED, mono = true)
        val bar = ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = rel.apkSizeBytes <= 0L
            max = 100
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        box.addView(statusTv)
        box.addSpace(activity, 6)
        box.addView(bar)
        box.addSpace(activity, 6)
        box.addView(detailTv)

        val dlg = AlertDialog.Builder(activity)
            .setTitle(I18n.pick(lang, "Downloading Update", "আপডেট ডাউনলোড হচ্ছে"))
            .setView(box)
            .setCancelable(false)
            .create()
        dlg.show()

        executor.execute {
            try {
                val apkFile = AppUpdateChecker.downloadApk(
                    activity.applicationContext,
                    rel.apkDownloadUrl,
                    rel.apkSizeBytes
                ) { done, total ->
                    mainHandler.post {
                        if (total > 0) {
                            val pct = ((done * 100L) / total).toInt().coerceIn(0, 100)
                            bar.isIndeterminate = false
                            bar.progress = pct
                            statusTv.text = "$pct%  ·  ${AppUpdateChecker.formatSizeMb(done)} / ${AppUpdateChecker.formatSizeMb(total)}"
                        } else {
                            bar.isIndeterminate = true
                            statusTv.text = AppUpdateChecker.formatSizeMb(done)
                        }
                    }
                }
                mainHandler.post {
                    try { if (dlg.isShowing) dlg.dismiss() } catch (_: Exception) {}
                    if (!activity.isFinishing) {
                        installApk(activity, lang, apkFile, rel.releasePageUrl)
                    }
                }
            } catch (e: Exception) {
                mainHandler.post {
                    try { if (dlg.isShowing) dlg.dismiss() } catch (_: Exception) {}
                    if (!activity.isFinishing) {
                        AlertDialog.Builder(activity)
                            .setTitle(I18n.pick(lang, "Download Failed", "ডাউনলোড ব্যর্থ"))
                            .setMessage(e.message ?: "Network error")
                            .setPositiveButton(I18n.pick(lang, "Open Browser", "ব্রাউজারে খুলুন")) { _, _ ->
                                openUrl(activity, rel.apkDownloadUrl.ifEmpty { rel.releasePageUrl })
                            }
                            .setNegativeButton(I18n.pick(lang, "Close", "বন্ধ"), null)
                            .show()
                    }
                }
            }
        }
    }

    private fun installApk(activity: Activity, lang: String, apkFile: File, fallbackUrl: String) {
        try {
            // Android 8.0+ (API 26+) requires per-app "Install unknown apps" permission
            if (Build.VERSION.SDK_INT >= 26 && !activity.packageManager.canRequestPackageInstalls()) {
                AlertDialog.Builder(activity)
                    .setTitle(I18n.pick(lang, "Allow App Install", "ইনস্টল অনুমতি দিন"))
                    .setMessage(
                        I18n.pick(
                            lang,
                            "Enable \"Install unknown apps\" for Asfi Telecom Admin, then tap Install again.",
                            "আপডেট ইনস্টল করতে \"Install unknown apps\" চালু করুন।"
                        )
                    )
                    .setPositiveButton(I18n.pick(lang, "Open Settings", "সেটিংস")) { _, _ ->
                        try {
                            val i = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${activity.packageName}"))
                            activity.startActivity(i)
                        } catch (_: Exception) {
                            openUrl(activity, fallbackUrl)
                        }
                    }
                    .setNegativeButton(I18n.pick(lang, "Cancel", "বাতিল"), null)
                    .show()
                return
            }

            val apkUri = if (Build.VERSION.SDK_INT >= 24) {
                ApkFileProvider.getContentUri()
            } else {
                Uri.fromFile(apkFile)
            }

            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (Build.VERSION.SDK_INT >= 24) {
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }
            activity.startActivity(intent)
        } catch (e: Exception) {
            UiKit.toast(activity, "Installer error: ${e.message}")
            openUrl(activity, fallbackUrl)
        }
    }

    private fun openUrl(activity: Activity, url: String) {
        try {
            activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: Exception) {
            UiKit.copyToClipboard(activity, "Release URL", url)
        }
    }
}
