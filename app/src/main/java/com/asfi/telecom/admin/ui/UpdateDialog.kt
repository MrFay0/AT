package com.asfi.telecom.admin.ui

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import com.asfi.telecom.admin.BuildConfig
import com.asfi.telecom.admin.data.SessionPrefs
import com.asfi.telecom.admin.net.ApkFileProvider
import com.asfi.telecom.admin.net.AppUpdateChecker
import com.asfi.telecom.admin.util.I18n
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.Executors

/**
 * Shows a clean in-app update prompt when a newer GitHub Release APK is available,
 * streams download progress, verifies APK signature/version before installing,
 * and launches the Android Package Installer safely across API 16–36.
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
                        val releaseUrl = "https://github.com/${BuildConfig.GITHUB_REPO}/releases/latest"
                        UiKit.showThemedDialog(
                            context = activity,
                            title = I18n.pick(lang, "Update Check Failed", "আপডেট চেক ব্যর্থ"),
                            message = I18n.pick(
                                lang,
                                "${result.message}\n\nRelease page: $releaseUrl",
                                "${result.message}\n\nরিলিজ পেজ: $releaseUrl"
                            ),
                            positiveLabel = I18n.pick(lang, "Open GitHub", "GitHub খুলুন"),
                            neutralLabel = I18n.pick(lang, "Copy Link", "লিংক কপি"),
                            negativeLabel = I18n.pick(lang, "Close", "বন্ধ"),
                            lang = lang,
                            onPositive = {
                                openUrl(activity, releaseUrl)
                            },
                            onNeutral = {
                                UiKit.copyToClipboard(activity, "GitHub Release", releaseUrl)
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
        val box = UiKit.vBox(activity, 4)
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

        val dlg = UiKit.showThemedDialog(
            context = activity,
            title = I18n.pick(lang, "Downloading Update", "আপডেট ডাউনলোড হচ্ছে"),
            bodyView = box,
            cancelable = false,
            lang = lang
        )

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
                        UiKit.showThemedDialog(
                            context = activity,
                            title = I18n.pick(lang, "Download Failed", "ডাউনলোড ব্যর্থ"),
                            message = AppUpdateChecker.formatNetworkError(e),
                            positiveLabel = I18n.pick(lang, "Open Browser", "ব্রাউজারে খুলুন"),
                            negativeLabel = I18n.pick(lang, "Close", "বন্ধ"),
                            lang = lang,
                            onPositive = {
                                openUrl(activity, rel.apkDownloadUrl.ifEmpty { rel.releasePageUrl })
                            }
                        )
                    }
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun extractSignatureSha256(info: PackageInfo?): String? {
        if (info == null) return null
        val sigBytes: ByteArray? = if (Build.VERSION.SDK_INT >= 28 && info.signingInfo != null) {
            val sInfo = info.signingInfo!!
            val sigs = if (sInfo.hasMultipleSigners()) sInfo.apkContentsSigners else sInfo.signingCertificateHistory
            sigs?.firstOrNull()?.toByteArray()
        } else {
            info.signatures?.firstOrNull()?.toByteArray()
        }
        if (sigBytes == null || sigBytes.isEmpty()) return null
        return try {
            val digest = MessageDigest.getInstance("SHA-256").digest(sigBytes)
            digest.joinToString("") { "%02X".format(it) }.take(12)
        } catch (_: Exception) {
            null
        }
    }

    @Suppress("DEPRECATION")
    private fun getVersionCodeCompat(info: PackageInfo): Long =
        if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()

    @Suppress("DEPRECATION")
    private fun installApk(activity: Activity, lang: String, apkFile: File, fallbackUrl: String) {
        try {
            // Pre-flight APK integrity, package, version, and signing key check
            val pm = activity.packageManager
            val sigFlags = if (Build.VERSION.SDK_INT >= 28) {
                PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES
            } else {
                PackageManager.GET_SIGNATURES
            }
            val archiveInfo = try {
                pm.getPackageArchiveInfo(apkFile.absolutePath, sigFlags)
            } catch (_: Exception) {
                null
            }
            if (archiveInfo == null || apkFile.length() <= 0L) {
                UiKit.showThemedDialog(
                    context = activity,
                    title = I18n.pick(lang, "Update File Corrupt", "আপডেট ফাইল নষ্ট"),
                    message = I18n.pick(
                        lang,
                        "The downloaded APK (${AppUpdateChecker.formatSizeMb(apkFile.length())}) could not be read. Please open the GitHub Release page to download it directly.",
                        "ডাউনলোড হওয়া APK পড়া যায়নি। সরাসরি GitHub থেকে ডাউনলোড করুন।"
                    ),
                    positiveLabel = I18n.pick(lang, "Open Release", "রিলিজ খুলুন"),
                    negativeLabel = I18n.pick(lang, "Close", "বন্ধ"),
                    lang = lang,
                    onPositive = { openUrl(activity, fallbackUrl) }
                )
                return
            }

            if (archiveInfo.packageName != activity.packageName) {
                UiKit.showThemedDialog(
                    context = activity,
                    title = I18n.pick(lang, "Package Mismatch", "প্যাকেজ মিলছে না"),
                    message = I18n.pick(
                        lang,
                        "Downloaded APK package (${archiveInfo.packageName}) does not match this app (${activity.packageName}).",
                        "ডাউনলোড করা APK এর প্যাকেজ নাম মিলছে না।"
                    ),
                    positiveLabel = I18n.pick(lang, "Open Release", "রিলিজ খুলুন"),
                    negativeLabel = I18n.pick(lang, "Close", "বন্ধ"),
                    lang = lang,
                    onPositive = { openUrl(activity, fallbackUrl) }
                )
                return
            }

            val installedInfo = try {
                pm.getPackageInfo(activity.packageName, sigFlags)
            } catch (_: Exception) {
                null
            }
            if (installedInfo != null) {
                val installedCode = getVersionCodeCompat(installedInfo)
                val archiveCode = getVersionCodeCompat(archiveInfo)
                if (archiveCode < installedCode) {
                    UiKit.showThemedDialog(
                        context = activity,
                        title = I18n.pick(lang, "Version Downgrade Blocked", "পুরোনো ভার্সন"),
                        message = I18n.pick(
                            lang,
                            "Android cannot install build #$archiveCode over newer build #$installedCode. Wait for a newer release or uninstall the old build first.",
                            "বর্তমান বিল্ড #$installedCode এর উপর পুরোনো বিল্ড #$archiveCode ইনস্টল করা যাবে না।"
                        ),
                        positiveLabel = I18n.pick(lang, "Open Release", "রিলিজ খুলুন"),
                        negativeLabel = I18n.pick(lang, "Close", "বন্ধ"),
                        lang = lang,
                        onPositive = { openUrl(activity, fallbackUrl) }
                    )
                    return
                }

                val installedSig = extractSignatureSha256(installedInfo)
                val archiveSig = extractSignatureSha256(archiveInfo)
                if (installedSig != null && archiveSig != null && installedSig != archiveSig) {
                    UiKit.showThemedDialog(
                        context = activity,
                        title = I18n.pick(lang, "Signing Key Mismatch", "প্যাকেজ সিগনেচার মিলছে না"),
                        message = I18n.pick(
                            lang,
                            "Android showed \"package conflicts with existing package\" because the old app on this device was signed with a different key.\n\nInstalled key: $installedSig\nNew APK key: $archiveSig\n\nFix (one time only):\n1. Make sure you synced or exported a JSON Backup in Settings.\n2. Tap \"Uninstall Old\" below.\n3. Install the new APK from GitHub Release.\n\nAfter this, all future updates will install smoothly in-app!",
                            "এই ফোনের পুরোনো অ্যাপটি ভিন্ন সিগনেচার দিয়ে তৈরি, তাই সরাসরি আপডেট হচ্ছে না।\n\nপুরোনো কী: $installedSig\nনতুন কী: $archiveSig\n\nসমাধান (একবারই):\n১. সেটিংস থেকে JSON ব্যাকআপ নিন বা ক্লাউড সিঙ্ক করুন।\n২. নিচের \"Uninstall Old\" চাপুন।\n৩. GitHub থেকে নতুন APK ইনস্টল করুন।"
                        ),
                        positiveLabel = I18n.pick(lang, "Uninstall Old", "পুরোনো অ্যাপ মুছুন"),
                        neutralLabel = I18n.pick(lang, "Open Release", "রিলিজ খুলুন"),
                        negativeLabel = I18n.pick(lang, "Cancel", "বাতিল"),
                        lang = lang,
                        onPositive = {
                            try {
                                val del = Intent(Intent.ACTION_DELETE, Uri.parse("package:${activity.packageName}"))
                                activity.startActivity(del)
                            } catch (_: Exception) {
                                openUrl(activity, fallbackUrl)
                            }
                        },
                        onNeutral = { openUrl(activity, fallbackUrl) }
                    )
                    return
                }
            }

            // Android 8.0+ (API 26+) requires per-app "Install unknown apps" permission
            if (Build.VERSION.SDK_INT >= 26 && !pm.canRequestPackageInstalls()) {
                UiKit.showThemedDialog(
                    context = activity,
                    title = I18n.pick(lang, "Allow App Install", "ইনস্টল অনুমতি দিন"),
                    message = I18n.pick(
                        lang,
                        "Enable \"Install unknown apps\" for Asfi Telecom Admin, then tap Install again.",
                        "আপডেট ইনস্টল করতে \"Install unknown apps\" চালু করুন।"
                    ),
                    positiveLabel = I18n.pick(lang, "Open Settings", "সেটিংস"),
                    negativeLabel = I18n.pick(lang, "Cancel", "বাতিল"),
                    lang = lang,
                    onPositive = {
                        try {
                            val i = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${activity.packageName}"))
                            activity.startActivity(i)
                        } catch (_: Exception) {
                            openUrl(activity, fallbackUrl)
                        }
                    }
                )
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
