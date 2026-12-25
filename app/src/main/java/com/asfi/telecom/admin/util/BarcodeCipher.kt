package com.asfi.telecom.admin.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import com.asfi.telecom.admin.model.FormatUtil
import com.asfi.telecom.admin.model.Product
import java.util.Locale
import java.util.Random
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * Exact port of src/utils/barcodeCipher.ts plus zero-dependency Code 128B barcode renderer
 * compatible with Android 4.1.2 (API 16).
 */
object BarcodeCipher {
    private val HUNDRED_LETTERS = arrayOf("A", "B", "C", "D", "E")

    private fun indexToBlockLetters(blockIndex: Int): String {
        if (blockIndex < 26) {
            return ('A' + max(0, blockIndex)).toString()
        }
        val first = (blockIndex / 26) - 1
        val second = blockIndex % 26
        val c1 = 'A' + min(25, max(0, first))
        val c2 = 'A' + second
        return "$c1$c2"
    }

    private fun blockLettersToIndex(letters: String): Int {
        return when (letters.length) {
            1 -> letters[0] - 'A'
            2 -> (letters[0] - 'A' + 1) * 26 + (letters[1] - 'A')
            else -> -1
        }
    }

    /**
     * Encodes selling price (BDT) into the Asfi Telecom 3-char cipher:
     * - 1st char (500-step): A = 0-499, B = 500-999, C = 1000-1499, D = 1500-1999...
     * - 2nd char (100-step): A = 0, B = 100, C = 200, D = 300, E = 400
     * - 3rd char (10-step): 0..9 -> 0..90
     */
    fun encodePriceCode(sellingPrice: Double): String {
        val safe = if (sellingPrice.isFinite() && sellingPrice >= 0.0) sellingPrice else 0.0
        val snappedTens = (floor(safe / 10.0) * 10.0).toInt()
        val blockIdx = snappedTens / 500
        val remainder = snappedTens % 500
        val hundredIdx = min(4, remainder / 100)
        val tensDigit = min(9, (remainder % 100) / 10)
        return "${indexToBlockLetters(blockIdx)}${HUNDRED_LETTERS[hundredIdx]}$tensDigit"
    }

    data class DecodeResult(
        val valid: Boolean,
        val amount: Int,
        val normalized: String,
        val breakdown: String
    )

    fun decodePriceCode(rawCode: String): DecodeResult {
        val normalized = rawCode.trim().uppercase(Locale.US)
        val regex = Regex("^([A-Z]{1,2})([A-E])([0-9])$")
        val match = regex.matchEntire(normalized)
            ?: return DecodeResult(false, 0, normalized, "")

        val blockLetters = match.groupValues[1]
        val hundredLetter = match.groupValues[2]
        val tensDigit = match.groupValues[3].toIntOrNull()
            ?: return DecodeResult(false, 0, normalized, "")

        val blockIdx = blockLettersToIndex(blockLetters)
        val hundredIdx = HUNDRED_LETTERS.indexOf(hundredLetter)
        if (blockIdx < 0 || hundredIdx < 0) {
            return DecodeResult(false, 0, normalized, "")
        }

        val blockVal = blockIdx * 500
        val hundredVal = hundredIdx * 100
        val tensVal = tensDigit * 10
        val amount = blockVal + hundredVal + tensVal
        return DecodeResult(
            valid = true,
            amount = amount,
            normalized = normalized,
            breakdown = "$blockLetters ($blockVal) + $hundredLetter ($hundredVal) + $tensDigit ($tensVal) = ${FormatUtil.formatBDT(amount.toDouble())}"
        )
    }

    fun generateProductSku(existingSkus: Set<String> = emptySet()): String {
        val chars = "0123456789ABCDEFGHJKLMNPQRSTUVWXYZ"
        val rnd = Random()
        val upperTaken = existingSkus.map { it.trim().uppercase(Locale.US) }.toSet()
        for (attempt in 0 until 25) {
            val sb = StringBuilder("AT-")
            for (i in 0 until 6) {
                sb.append(chars[rnd.nextInt(chars.length)])
            }
            val candidate = sb.toString()
            if (candidate !in upperTaken) return candidate
        }
        val tail = System.currentTimeMillis().toString(36).uppercase(Locale.US)
        return "AT-" + tail.takeLast(6)
    }

    fun getEffectiveProductSku(product: Product): String {
        val clean = product.sku.trim().uppercase(Locale.US)
        if (Regex("^[A-Z0-9\\-]{4,24}$").matches(clean)) return clean
        var hash = 0L
        for (ch in product.id) {
            hash = ((hash * 31L) + ch.code) and 0xFFFFFFFFL
        }
        val code = hash.toString(36).uppercase(Locale.US).padStart(6, '0').takeLast(6)
        return "AT-$code"
    }

    fun getEffectivePriceCode(product: Product): String {
        return if (Regex("^[A-Z]{1,2}[A-E][0-9]$").matches(product.priceCode)) {
            product.priceCode
        } else {
            encodePriceCode(product.price)
        }
    }

    // Standard Code 128 patterns (values 0..106)
    internal val CODE128_PATTERNS = arrayOf(
        "212222", "222122", "222221", "121223", "121322", "131222", "122213", "122312", "132212", "221213",
        "221312", "231212", "112232", "122132", "122231", "113222", "123122", "123221", "223211", "221132",
        "221231", "213212", "223112", "312131", "311222", "321122", "321221", "312212", "322112", "322211",
        "212123", "212321", "232121", "111323", "131123", "131321", "112313", "132113", "132311", "211313",
        "231113", "231311", "112133", "112331", "132131", "113123", "113321", "133121", "313121", "211331",
        "231131", "213113", "213311", "213131", "311123", "311321", "331121", "312113", "312311", "332111",
        "314111", "221411", "431111", "111224", "111422", "121124", "121421", "141122", "141221", "112214",
        "112412", "122114", "122411", "142112", "142211", "241211", "221114", "413111", "241112", "134111",
        "111242", "121142", "121241", "114212", "124112", "124211", "411212", "421112", "421211", "212141",
        "214121", "412121", "111143", "111341", "131141", "114113", "114311", "411113", "411311", "113141",
        "114131", "311141", "411131", "211412", "211214", "211232", "2331112"
    )

    /**
     * Generates a crisp printable barcode sticker Bitmap (Asfi Telecom style: Name, Code128B bars, SKU, Price Cipher)
     */
    fun renderStickerBitmap(
        shopName: String,
        productName: String,
        sku: String,
        priceCode: String,
        widthPx: Int = 600,
        heightPx: Int = 300
    ): Bitmap {
        val bmp = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0B1F3A")
            style = Paint.Style.STROKE
            strokeWidth = 4f
        }
        canvas.drawRect(6f, 6f, widthPx - 6f, heightPx - 6f, borderPaint)

        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0B1F3A")
            textSize = 24f
            isFakeBoldText = true
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(shopName.uppercase(Locale.US), widthPx / 2f, 38f, headerPaint)

        val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#334155")
            textSize = 20f
            textAlign = Paint.Align.CENTER
        }
        val shortName = if (productName.length > 34) productName.substring(0, 32) + "…" else productName
        canvas.drawText(shortName, widthPx / 2f, 66f, namePaint)

        // Encode Code 128B
        val safeSku = sku.trim().uppercase(Locale.US).filter { it.code in 32..126 }.ifEmpty { "AT-000000" }
        val values = ArrayList<Int>()
        values.add(104) // Start Code B
        var checksum = 104
        for ((idx, ch) in safeSku.withIndex()) {
            val v = ch.code - 32
            values.add(v)
            checksum += v * (idx + 1)
        }
        values.add(checksum % 103)
        values.add(106) // Stop

        val widths = StringBuilder()
        for (v in values) widths.append(CODE128_PATTERNS[v])
        var totalModules = 0
        for (ch in widths) totalModules += (ch - '0')

        val quietModules = 14
        val usableWidth = widthPx - 60f
        val moduleWidth = usableWidth / (totalModules + quietModules).toFloat()
        var curX = 30f + (quietModules / 2f) * moduleWidth
        val barTop = 84f
        val barBottom = heightPx - 74f
        val barPaint = Paint().apply {
            color = Color.BLACK
            style = Paint.Style.FILL
        }
        var isBar = true
        for (ch in widths) {
            val w = (ch - '0') * moduleWidth
            if (isBar) {
                canvas.drawRect(curX, barTop, curX + w, barBottom, barPaint)
            }
            curX += w
            isBar = !isBar
        }

        // Bottom row: SKU + Price Cipher badge
        val skuPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 26f
            isFakeBoldText = true
            textAlign = Paint.Align.LEFT
        }
        canvas.drawText(safeSku, 34f, heightPx - 28f, skuPaint)

        val badgeRect = Rect(widthPx - 146, heightPx - 60, widthPx - 28, heightPx - 16)
        val badgeBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#EAB308")
            style = Paint.Style.FILL
        }
        canvas.drawRect(badgeRect, badgeBg)

        val codePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0B1F3A")
            textSize = 26f
            isFakeBoldText = true
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(priceCode, badgeRect.exactCenterX(), heightPx - 28f, codePaint)

        return bmp
    }
}
