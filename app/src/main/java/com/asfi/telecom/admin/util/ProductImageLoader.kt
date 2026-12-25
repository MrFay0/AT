package com.asfi.telecom.admin.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.util.Base64
import android.util.LruCache
import android.widget.ImageView
import com.asfi.telecom.admin.data.StarterCatalog
import com.asfi.telecom.admin.net.Tls12SocketFactory
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import javax.net.ssl.HttpsURLConnection

/**
 * Pure-Android (API 16+) product photo loader & compressor.
 * - Renders Firestore base64 data URLs (`data:image/jpeg;base64,...`) and `https://` URLs.
 * - Falls back cleanly to StarterCatalog placeholder drawables.
 * - Compresses picked gallery photos to <= 42,000 chars so firestore.rules (<= 45,000) passes cleanly.
 */
object ProductImageLoader {
    private const val MAX_DATA_URL_CHARS = 42_000
    private val mainHandler = Handler(Looper.getMainLooper())
    private val executor = Executors.newFixedThreadPool(2) { r ->
        Thread {
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
            r.run()
        }.apply {
            isDaemon = true
            name = "asfi-img-loader"
        }
    }

    // Memory-safe cache (~4 MB) so Android 4.1.2 Galaxy Tab 2 stays snappy
    private val cache = object : LruCache<String, Bitmap>(4 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int =
            (value.rowBytes * value.height) / 1024
    }

    fun loadInto(imageView: ImageView, imageUrl: String, targetSizePx: Int = 220) {
        val raw = imageUrl.trim()
        imageView.tag = raw

        if (raw.isEmpty() || raw.startsWith("key:")) {
            imageView.setImageResource(StarterCatalog.resolveDrawableRes(raw))
            return
        }

        val cacheKey = "${raw.hashCode()}_${raw.length}_$targetSizePx"
        cache.get(cacheKey)?.let {
            if (!it.isRecycled) {
                imageView.setImageBitmap(it)
                return
            }
        }

        // Immediate placeholder while decoding/downloading off main thread
        imageView.setImageResource(StarterCatalog.resolveDrawableRes("key:accessories"))

        executor.execute {
            val bmp = try {
                when {
                    raw.startsWith("data:image/", ignoreCase = true) ->
                        decodeDataUrl(raw, targetSizePx)
                    raw.startsWith("http://", ignoreCase = true) || raw.startsWith("https://", ignoreCase = true) ->
                        fetchRemoteBitmap(raw, targetSizePx)
                    else -> null
                }
            } catch (_: Throwable) {
                null
            }

            if (bmp != null) {
                cache.put(cacheKey, bmp)
                mainHandler.post {
                    if (imageView.tag == raw && !bmp.isRecycled) {
                        imageView.setImageBitmap(bmp)
                    }
                }
            }
        }
    }

    private fun decodeDataUrl(dataUrl: String, maxDim: Int): Bitmap? {
        val commaIdx = dataUrl.indexOf(',')
        if (commaIdx < 0) return null
        val b64 = dataUrl.substring(commaIdx + 1).trim()
        if (b64.isEmpty()) return null
        val bytes = Base64.decode(b64, Base64.DEFAULT)
        return decodeSampled(bytes, maxDim)
    }

    private fun fetchRemoteBitmap(urlStr: String, maxDim: Int): Bitmap? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                if (this is HttpsURLConnection) Tls12SocketFactory.applyIfLegacy(this)
                connectTimeout = 8000
                readTimeout = 10000
                instanceFollowRedirects = true
            }
            if (conn.responseCode !in 200..299) return null
            val bytes = conn.inputStream.use { it.readBytes() }
            decodeSampled(bytes, maxDim)
        } catch (_: Throwable) {
            null
        } finally {
            try { conn?.disconnect() } catch (_: Exception) {}
        }
    }

    private fun decodeSampled(bytes: ByteArray, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        val maxSide = maxOf(bounds.outWidth, bounds.outHeight)
        while (maxSide / sample > maxDim * 2) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }

    /**
     * Reads a selected image Uri via ContentResolver (zero storage permission needed)
     * and compresses it into a Firestore-safe JPEG data URL (<= 42,000 chars).
     */
    fun compressUriToDataUrl(context: Context, uri: Uri): String? {
        return try {
            val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            // Try progressively smaller dimensions & JPEG qualities until under MAX_DATA_URL_CHARS
            val sizes = intArrayOf(380, 320, 260, 220, 180)
            val qualities = intArrayOf(78, 66, 54, 44, 34)
            for (maxSide in sizes) {
                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxSide * 2) {
                    sample *= 2
                }
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, opts)
                    ?: continue
                val ratio = maxSide.toFloat() / maxOf(decoded.width, decoded.height).toFloat()
                val scaled = if (ratio < 1f) {
                    val w = (decoded.width * ratio).toInt().coerceAtLeast(1)
                    val h = (decoded.height * ratio).toInt().coerceAtLeast(1)
                    Bitmap.createScaledBitmap(decoded, w, h, true).also {
                        if (it != decoded) decoded.recycle()
                    }
                } else {
                    decoded
                }
                for (q in qualities) {
                    val baos = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, q, baos)
                    val encoded = "data:image/jpeg;base64," +
                        Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                    if (encoded.length <= MAX_DATA_URL_CHARS) {
                        scaled.recycle()
                        return encoded
                    }
                }
                scaled.recycle()
            }
            null
        } catch (_: Throwable) {
            null
        }
    }
}
