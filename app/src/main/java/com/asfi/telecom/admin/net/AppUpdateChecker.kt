package com.asfi.telecom.admin.net

import android.content.Context
import android.os.Build
import com.asfi.telecom.admin.BuildConfig
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import javax.net.ssl.HttpsURLConnection

/**
 * Checks GitHub Releases API over TLS 1.2 (Android 4.1.2 compatible) for newer APKs
 * and streams updates directly with redirect support and progress reporting.
 */
object AppUpdateChecker {

    data class ReleaseInfo(
        val tagName: String,
        val versionName: String,
        val title: String,
        val notes: String,
        val releasePageUrl: String,
        val apkDownloadUrl: String,
        val apkFileName: String,
        val apkSizeBytes: Long,
        val publishedAt: String
    )

    sealed class CheckResult {
        data class UpdateAvailable(val release: ReleaseInfo) : CheckResult()
        data class UpToDate(val latestTag: String) : CheckResult()
        data class Error(val message: String) : CheckResult()
    }

    fun checkLatestRelease(
        cachedEtag: String = "",
        cachedJson: String = "",
        onCacheUpdate: ((etag: String, json: String) -> Unit)? = null
    ): CheckResult {
        var conn: HttpURLConnection? = null
        return try {
            val apiUrl = "https://api.github.com/repos/${BuildConfig.GITHUB_REPO}/releases/latest"
            conn = openHttps(apiUrl).apply {
                requestMethod = "GET"
                connectTimeout = if (Build.VERSION.SDK_INT <= 21) 6000 else 3500
                readTimeout = if (Build.VERSION.SDK_INT <= 21) 7000 else 4500
                useCaches = true
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "AsfiTelecomAdmin/${BuildConfig.VERSION_NAME}")
                if (cachedEtag.isNotEmpty() && cachedJson.isNotEmpty()) {
                    setRequestProperty("If-None-Match", cachedEtag)
                }
            }
            val code = conn.responseCode
            if (code == 304 && cachedJson.isNotEmpty()) {
                return parseReleaseJson(cachedJson)
            }
            if (code == 404) {
                return CheckResult.UpToDate("none")
            }
            if (code == 403 || code == 429) {
                // GitHub REST API rate limit on shared mobile IPs: fall back to public redirect (no rate limit)
                try { conn.disconnect() } catch (_: Exception) {}
                conn = null
                return checkLatestViaRedirect() ?: if (cachedJson.isNotEmpty()) {
                    parseReleaseJson(cachedJson)
                } else {
                    CheckResult.Error("GitHub access blocked (HTTP $code — rate limit or private repo)")
                }
            }
            if (code !in 200..299) {
                return CheckResult.Error("HTTP $code")
            }

            val body = BufferedReader(InputStreamReader(conn.inputStream, "UTF-8")).use { it.readText() }
            val newEtag = conn.getHeaderField("ETag")?.trim() ?: ""
            if (newEtag.isNotEmpty() && onCacheUpdate != null) {
                onCacheUpdate(newEtag, body)
            }
            parseReleaseJson(body)
        } catch (e: Exception) {
            checkLatestViaRedirect() ?: CheckResult.Error(formatNetworkError(e))
        } finally {
            try { conn?.disconnect() } catch (_: Exception) {}
        }
    }

    fun formatNetworkError(e: Exception): String {
        val msg = e.message ?: ""
        val isSsl = e is javax.net.ssl.SSLException ||
            msg.contains("SSL handshake", ignoreCase = true) ||
            msg.contains("SSL23_GET_SERVER_HELLO", ignoreCase = true) ||
            msg.contains("handshake failure", ignoreCase = true)
        return if (isSsl) {
            "This older Android ${Build.VERSION.RELEASE} system cannot complete a modern secure (TLS 1.2) connection to GitHub. " +
                "Download the latest APK on a newer phone or computer and copy/share it to this device to update."
        } else {
            msg.ifEmpty { "Unable to check updates" }
        }
    }

    /**
     * Zero-rate-limit fallback: requests https://github.com/<repo>/releases/latest with redirects off
     * to read the latest tag from the 302 Location header without hitting api.github.com quota.
     */
    private fun checkLatestViaRedirect(): CheckResult? {
        var conn: HttpURLConnection? = null
        return try {
            val latestPageUrl = "https://github.com/${BuildConfig.GITHUB_REPO}/releases/latest"
            conn = openHttps(latestPageUrl).apply {
                instanceFollowRedirects = false
                requestMethod = "GET"
                connectTimeout = 4500
                readTimeout = 4500
                setRequestProperty("Accept", "text/html")
                setRequestProperty("User-Agent", "Mozilla/5.0 (Android) AsfiTelecomAdmin/${BuildConfig.VERSION_NAME}")
            }
            val code = conn.responseCode
            val loc = conn.getHeaderField("Location")?.trim() ?: ""
            if (code in 301..303 || code == 307 || code == 308) {
                val tag = loc.substringAfter("/releases/tag/", "").substringBefore("?").substringBefore("#").trim()
                if (tag.isEmpty()) return null
                val cleanVer = normalizeVersionName(tag)
                val apkFileName = "AsfiTelecomAdmin-v$cleanVer.apk"
                val apkUrl = "https://github.com/${BuildConfig.GITHUB_REPO}/releases/download/$tag/$apkFileName"
                val info = ReleaseInfo(
                    tagName = tag,
                    versionName = cleanVer,
                    title = "Asfi Telecom Admin $tag",
                    notes = "Latest release from GitHub (${BuildConfig.GITHUB_REPO}).",
                    releasePageUrl = "https://github.com/${BuildConfig.GITHUB_REPO}/releases/tag/$tag",
                    apkDownloadUrl = apkUrl,
                    apkFileName = apkFileName,
                    apkSizeBytes = 0L,
                    publishedAt = ""
                )
                return if (isNewerVersion(cleanVer, BuildConfig.VERSION_NAME)) {
                    CheckResult.UpdateAvailable(info)
                } else {
                    CheckResult.UpToDate(tag)
                }
            }
            if (code == 404) {
                return CheckResult.UpToDate("none")
            }
            null
        } catch (_: Exception) {
            null
        } finally {
            try { conn?.disconnect() } catch (_: Exception) {}
        }
    }

    private fun parseReleaseJson(body: String): CheckResult {
        val json = JSONObject(body)
        val tag = json.optString("tag_name", "").trim()
        if (tag.isEmpty()) {
            return CheckResult.UpToDate("none")
        }
        val cleanVer = normalizeVersionName(tag)
        val name = json.optString("name", tag).trim().ifEmpty { tag }
        val notes = json.optString("body", "").trim()
        val htmlUrl = json.optString("html_url", "https://github.com/${BuildConfig.GITHUB_REPO}/releases/latest")
        val publishedAt = json.optString("published_at", "").take(10)

        var apkUrl = ""
        var apkName = ""
        var apkSize = 0L
        val assets = json.optJSONArray("assets")
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val a = assets.optJSONObject(i) ?: continue
                val fname = a.optString("name", "")
                if (fname.lowercase(Locale.US).endsWith(".apk")) {
                    apkUrl = a.optString("browser_download_url", "")
                    apkName = fname
                    apkSize = a.optLong("size", 0L)
                    break
                }
            }
        }

        val info = ReleaseInfo(
            tagName = tag,
            versionName = cleanVer,
            title = name,
            notes = notes,
            releasePageUrl = htmlUrl,
            apkDownloadUrl = apkUrl,
            apkFileName = apkName,
            apkSizeBytes = apkSize,
            publishedAt = publishedAt
        )

        return if (isNewerVersion(cleanVer, BuildConfig.VERSION_NAME)) {
            CheckResult.UpdateAvailable(info)
        } else {
            CheckResult.UpToDate(tag)
        }
    }

    /**
     * Streams the APK into cacheDir/updates/asfi_update.apk (following GitHub 302 redirects).
     */
    fun downloadApk(
        context: Context,
        downloadUrl: String,
        expectedBytes: Long,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): File {
        val outFile = if (Build.VERSION.SDK_INT >= 24) {
            ApkFileProvider.getUpdateFile(context)
        } else {
            // On Android 4.1.2 - 6.0, the system package installer runs in a different UID
            // and needs a world-readable external cache file if available.
            val extDir = context.externalCacheDir ?: context.cacheDir
            val dir = File(extDir, "updates")
            if (!dir.exists()) dir.mkdirs()
            File(dir, ApkFileProvider.UPDATE_FILE_NAME)
        }
        val tmpFile = File(outFile.parentFile, "${ApkFileProvider.UPDATE_FILE_NAME}.part")
        if (tmpFile.exists()) tmpFile.delete()

        var currentUrl = downloadUrl
        var redirects = 0
        var conn: HttpURLConnection? = null
        try {
            while (redirects < 6) {
                conn = openHttps(currentUrl).apply {
                    instanceFollowRedirects = false
                    requestMethod = "GET"
                    connectTimeout = 15000
                    readTimeout = 30000
                    setRequestProperty("User-Agent", "AsfiTelecomAdmin/${BuildConfig.VERSION_NAME}")
                }
                val code = conn.responseCode
                if (code in 301..303 || code == 307 || code == 308) {
                    val loc = conn.getHeaderField("Location")
                        ?: throw IllegalStateException("Redirect missing Location")
                    conn.disconnect()
                    conn = null
                    currentUrl = loc
                    redirects++
                    continue
                }
                if (code !in 200..299) {
                    throw IllegalStateException("Download failed (HTTP $code)")
                }

                val total = conn.contentLength.toLong().let { if (it > 0) it else expectedBytes }
                var downloaded = 0L
                val buf = ByteArray(16 * 1024)
                BufferedInputStream(conn.inputStream).use { input ->
                    FileOutputStream(tmpFile).use { output ->
                        var lastReportMs = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            output.write(buf, 0, n)
                            downloaded += n
                            val now = System.currentTimeMillis()
                            if (now - lastReportMs >= 120L) {
                                lastReportMs = now
                                onProgress(downloaded, total)
                            }
                        }
                        output.flush()
                    }
                }
                onProgress(downloaded, if (total > 0) total else downloaded)
                if (downloaded <= 0L) {
                    throw IllegalStateException("Downloaded APK file is empty")
                }
                if (total > 0L && downloaded != total) {
                    throw IllegalStateException("Incomplete download (${formatSizeMb(downloaded)} of ${formatSizeMb(total)})")
                }

                if (outFile.exists()) outFile.delete()
                if (!tmpFile.renameTo(outFile)) {
                    throw IllegalStateException("Failed to finalize update file")
                }
                if (Build.VERSION.SDK_INT < 24) {
                    try {
                        outFile.setReadable(true, false)
                    } catch (_: Exception) {}
                }
                return outFile
            }
            throw IllegalStateException("Too many redirects")
        } catch (e: Exception) {
            if (tmpFile.exists()) tmpFile.delete()
            throw e
        } finally {
            try { conn?.disconnect() } catch (_: Exception) {}
        }
    }

    private fun openHttps(urlStr: String): HttpURLConnection {
        val url = URL(urlStr)
        val conn = url.openConnection() as HttpURLConnection
        if (conn is HttpsURLConnection) {
            Tls12SocketFactory.applyIfLegacy(conn)
        }
        return conn
    }

    fun normalizeVersionName(raw: String): String {
        val trimmed = raw.trim().removePrefix("v").removePrefix("V")
        val beforeBuild = trimmed.substringBefore("-").substringBefore("+")
        return beforeBuild.trim()
    }

    /**
     * Compares numeric version tuples (e.g. "1.0.12" > "1.0.2" > "1.0.0").
     */
    fun isNewerVersion(candidateRaw: String, installedRaw: String): Boolean {
        val cand = parseVersionParts(candidateRaw)
        val inst = parseVersionParts(installedRaw)
        if (cand.isEmpty()) return false
        val maxLen = maxOf(cand.size, inst.size)
        for (i in 0 until maxLen) {
            val c = cand.getOrElse(i) { 0 }
            val k = inst.getOrElse(i) { 0 }
            if (c != k) return c > k
        }
        return false
    }

    private fun parseVersionParts(raw: String): List<Int> {
        val clean = normalizeVersionName(raw)
        if (clean.isEmpty()) return emptyList()
        return Regex("\\d+").findAll(clean).map { it.value.toIntOrNull() ?: 0 }.toList()
    }

    fun formatSizeMb(bytes: Long): String {
        if (bytes <= 0L) return ""
        val mb = bytes / (1024.0 * 1024.0)
        return String.format(Locale.US, "%.1f MB", mb)
    }
}
