package com.asfi.telecom.admin.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.asfi.telecom.admin.model.Product
import com.asfi.telecom.admin.net.ApkFileProvider
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

/**
 * Zero-dependency pure-Kotlin PDF 1.4 writer generating print-ready A4 multi-label barcode sheets.
 * Compatible with Android 4.1.2 (API 16) through Android 16 (API 36) without PdfDocument (API 19+).
 *
 * Each sticker displays:
 * 1. Product Name
 * 2. Vector Code 128B Barcode + SKU
 * 3. Price Code (Cipher) badge
 */
object BarcodeSheetPdf {
    data class SheetItem(
        val product: Product,
        val copies: Int
    )

    data class GridPreset(
        val id: String,
        val label: String,
        val cols: Int,
        val rows: Int
    ) {
        val perPage: Int get() = cols * rows
    }

    val PRESETS = listOf(
        GridPreset("2x5", "2×5 Large (10/page)", 2, 5),
        GridPreset("2x6", "2×6 Big (12/page)", 2, 6),
        GridPreset("3x8", "3×8 (24/page)", 3, 8),
        GridPreset("3x10", "3×10 (30/page)", 3, 10),
        GridPreset("4x10", "4×10 (40/page)", 4, 10)
    )

    private const val A4_W = 595f
    private const val A4_H = 842f

    fun generateSheetPdf(
        context: Context,
        items: List<SheetItem>,
        preset: GridPreset,
        showCutLines: Boolean = true,
        lang: String = "en"
    ): File {
        val expanded = ArrayList<Product>()
        for (item in items) {
            val safeCopies = item.copies.coerceIn(1, 200)
            for (i in 0 until safeCopies) {
                expanded.add(item.product)
                if (expanded.size >= 400) break
            }
            if (expanded.size >= 400) break
        }
        require(expanded.isNotEmpty()) { "Select at least one product label." }

        val perPage = preset.perPage
        val pageCount = (expanded.size + perPage - 1) / perPage
        val pageStreams = ArrayList<ByteArray>(pageCount)

        val marginX = 24f
        val marginY = 24f
        val gapX = 8f
        val gapY = 6f
        val cellW = (A4_W - marginX * 2f - gapX * (preset.cols - 1)) / preset.cols.toFloat()
        val cellH = (A4_H - marginY * 2f - gapY * (preset.rows - 1)) / preset.rows.toFloat()

        for (pageIdx in 0 until pageCount) {
            val sb = StringBuilder(4096)
            val start = pageIdx * perPage
            val end = minOf(expanded.size, start + perPage)

            for (slot in start until end) {
                val localIdx = slot - start
                val col = localIdx % preset.cols
                val row = localIdx / preset.cols
                val p = expanded[slot]

                val x = marginX + col * (cellW + gapX)
                // PDF Y grows upward from bottom-left
                val yTop = A4_H - marginY - row * (cellH + gapY)
                val yBot = yTop - cellH

                drawStickerVector(sb, p, x, yBot, cellW, cellH, showCutLines, lang)
            }
            pageStreams.add(sb.toString().toByteArray(Charsets.ISO_8859_1))
        }

        val pdfBytes = assemblePdf14(pageStreams)
        val outFile = if (Build.VERSION.SDK_INT >= 24) {
            ApkFileProvider.getBarcodePdfFile(context)
        } else {
            val extDir = context.externalCacheDir ?: context.cacheDir
            val dir = File(extDir, "exports")
            if (!dir.exists()) dir.mkdirs()
            File(dir, ApkFileProvider.BARCODE_PDF_NAME)
        }
        FileOutputStream(outFile).use { it.write(pdfBytes) }
        if (Build.VERSION.SDK_INT < 24) {
            try { outFile.setReadable(true, false) } catch (_: Exception) {}
        }
        return outFile
    }

    private fun drawStickerVector(
        sb: StringBuilder,
        product: Product,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        showCutLines: Boolean,
        lang: String
    ) {
        val sku = BarcodeCipher.getEffectiveProductSku(product)
        val priceCode = BarcodeCipher.getEffectivePriceCode(product)
        val rawName = if (lang == "bn" && product.nameEn.isNotBlank()) product.nameEn else product.nameEn.ifBlank { product.nameBn }
        val cleanName = sanitizeAscii(rawName).ifBlank { sku }
        val isLarge = w > 220f && h > 115f
        val maxChars = if (w < 140f) 22 else if (isLarge) 38 else 28
        val displayName = if (cleanName.length > maxChars) cleanName.substring(0, maxChars - 1) + "." else cleanName

        // Optional dashed cut border
        if (showCutLines) {
            sb.append("q 0.72 0.77 0.84 RG 0.5 w [2 2] 0 d ")
            sb.append(f(x)).append(' ').append(f(y)).append(' ').append(f(w)).append(' ').append(f(h)).append(" re S Q\n")
        }

        val padX = if (isLarge) 10f else 6f
        // 1. Product Name (top)
        val nameFontSize = when {
            isLarge -> 10.8f
            h < 76f -> 6.5f
            else -> 7.6f
        }
        val nameY = y + h - nameFontSize - if (isLarge) 9f else 5f
        sb.append("BT /F2 ").append(f(nameFontSize)).append(" Tf 0.04 0.12 0.23 rg ")
        sb.append(f(x + padX)).append(' ').append(f(nameY)).append(" Td (")
            .append(pdfEscape(displayName)).append(") Tj ET\n")

        // 2. Vector Code 128B Barcode (middle)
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
        for (v in values) widths.append(BarcodeCipher.CODE128_PATTERNS[v])
        var totalModules = 0
        for (ch in widths) totalModules += (ch - '0')

        val quiet = if (isLarge) 14f else 10f
        val usableW = (w - padX * 2f).coerceAtLeast(40f)
        val moduleW = usableW / (totalModules + quiet)
        val barBot = y + if (isLarge) 26f else 18f
        val barTop = nameY - if (isLarge) 7f else 4f
        val barH = (barTop - barBot).coerceAtLeast(16f)

        var curX = x + padX + (quiet / 2f) * moduleW
        var isBar = true
        sb.append("0 0 0 rg ")
        for (ch in widths) {
            val bw = (ch - '0') * moduleW
            if (isBar) {
                sb.append(f(curX)).append(' ').append(f(barBot)).append(' ').append(f(bw)).append(' ').append(f(barH)).append(" re f\n")
            }
            curX += bw
            isBar = !isBar
        }

        // 3. Bottom row: SKU (left) + Price Cipher badge (right)
        val skuFontSize = when {
            isLarge -> 10.0f
            w < 140f -> 6.5f
            else -> 7.5f
        }
        sb.append("BT /F3 ").append(f(skuFontSize)).append(" Tf 0.06 0.09 0.16 rg ")
        sb.append(f(x + padX)).append(' ').append(f(y + if (isLarge) 9f else 6f)).append(" Td (")
            .append(pdfEscape(safeSku)).append(") Tj ET\n")

        val badgeW = when {
            isLarge -> 58f
            w < 140f -> 34f
            else -> 42f
        }
        val badgeH = if (isLarge) 17f else 12f
        val badgeX = x + w - padX - badgeW
        val badgeY = y + if (isLarge) 5f else 3.5f
        sb.append("0.92 0.70 0.03 rg ")
        sb.append(f(badgeX)).append(' ').append(f(badgeY)).append(' ').append(f(badgeW)).append(' ').append(f(badgeH)).append(" re f\n")
        val codeFontSize = when {
            isLarge -> 10.2f
            w < 140f -> 6.8f
            else -> 7.8f
        }
        val codeX = badgeX + (badgeW - priceCode.length * codeFontSize * 0.56f) / 2f
        sb.append("BT /F3 ").append(f(codeFontSize)).append(" Tf 0.04 0.12 0.23 rg ")
        sb.append(f(codeX.coerceAtLeast(badgeX + 2f))).append(' ').append(f(badgeY + if (isLarge) 4.5f else 3f)).append(" Td (")
            .append(pdfEscape(priceCode)).append(") Tj ET\n")
    }

    private fun assemblePdf14(pageStreams: List<ByteArray>): ByteArray {
        val out = ByteArrayOutputStream(pageStreams.size * 6000)
        val offsets = ArrayList<Int>()
        fun writeAscii(s: String) = out.write(s.toByteArray(Charsets.ISO_8859_1))

        writeAscii("%PDF-1.4\n%\u00E2\u00E3\u00CF\u00D3\n")
        offsets.add(0) // obj 0

        // Object layout:
        // 1: Catalog
        // 2: Pages
        // 3: Font Helvetica (/F1)
        // 4: Font Helvetica-Bold (/F2)
        // 5: Font Courier-Bold (/F3)
        // For each page i:
        //   pageObjId = 6 + i*2
        //   contentObjId = 7 + i*2
        val pageIds = pageStreams.indices.map { 6 + it * 2 }

        offsets.add(out.size())
        writeAscii("1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n")

        offsets.add(out.size())
        val kids = pageIds.joinToString(" ") { "$it 0 R" }
        writeAscii("2 0 obj\n<< /Type /Pages /Kids [ $kids ] /Count ${pageIds.size} >>\nendobj\n")

        offsets.add(out.size())
        writeAscii("3 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>\nendobj\n")

        offsets.add(out.size())
        writeAscii("4 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold >>\nendobj\n")

        offsets.add(out.size())
        writeAscii("5 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Courier-Bold >>\nendobj\n")

        for (i in pageStreams.indices) {
            val pageObj = 6 + i * 2
            val contentObj = 7 + i * 2
            val stream = pageStreams[i]

            offsets.add(out.size())
            writeAscii(
                "$pageObj 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] " +
                    "/Resources << /Font << /F1 3 0 R /F2 4 0 R /F3 5 0 R >> >> " +
                    "/Contents $contentObj 0 R >>\nendobj\n"
            )

            offsets.add(out.size())
            writeAscii("$contentObj 0 obj\n<< /Length ${stream.size} >>\nstream\n")
            out.write(stream)
            writeAscii("\nendstream\nendobj\n")
        }

        val xrefOffset = out.size()
        writeAscii("xref\n0 ${offsets.size}\n")
        writeAscii("0000000000 65535 f \n")
        for (i in 1 until offsets.size) {
            writeAscii(String.format(Locale.US, "%010d 00000 n \n", offsets[i]))
        }
        writeAscii("trailer\n<< /Size ${offsets.size} /Root 1 0 R >>\nstartxref\n$xrefOffset\n%%EOF\n")
        return out.toByteArray()
    }

    fun shareOrOpenPdf(context: Context, file: File, viewMode: Boolean = false) {
        val uri = if (Build.VERSION.SDK_INT >= 24) {
            ApkFileProvider.getExportUri(ApkFileProvider.BARCODE_PDF_URI_PATH)
        } else {
            Uri.fromFile(file)
        }
        val intent = if (viewMode) {
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/pdf")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (Build.VERSION.SDK_INT >= 24) addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Asfi Telecom Barcode Sheet (A4)")
                if (Build.VERSION.SDK_INT >= 24) addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        try {
            context.startActivity(Intent.createChooser(intent, if (viewMode) "Open / Print PDF" else "Share Barcode PDF"))
        } catch (_: Throwable) {
            // Fallback to share sheet if no PDF viewer installed
            if (viewMode) shareOrOpenPdf(context, file, viewMode = false)
        }
    }

    private fun sanitizeAscii(raw: String): String =
        raw.map { ch -> if (ch.code in 32..126) ch else ' ' }.joinToString("").replace(Regex("\\s+"), " ").trim()

    private fun pdfEscape(s: String): String =
        s.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)")

    private fun f(v: Float): String = String.format(Locale.US, "%.2f", v)
}
