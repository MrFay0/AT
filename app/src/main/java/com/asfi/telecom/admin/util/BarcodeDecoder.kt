package com.asfi.telecom.admin.util

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Full-frame, zero-dependency pure-Kotlin 1D barcode decoder for Android 4.1.2 (API 16+).
 * Scans horizontal rows, vertical columns, AND angled diagonals across the entire NV21 frame
 * with multi-pass adaptive thresholding so barcodes decode reliably anywhere in view.
 * Supports Code 128 (A/B/C, mod-103), EAN-13/UPC-A (mod-10), and Code 39.
 */
object BarcodeDecoder {

    data class ScanResult(
        val code: String,
        val format: String,
        val hits: Int
    )

    private val CODE128_MAP: Map<String, Int> by lazy {
        val m = HashMap<String, Int>(120)
        for (i in 0..105) {
            m[BarcodeCipher.CODE128_PATTERNS[i]] = i
        }
        m
    }

    private val CODE128_WIDTHS: Array<IntArray> by lazy {
        Array(106) { code ->
            val p = BarcodeCipher.CODE128_PATTERNS[code]
            IntArray(6) { i -> p[i] - '0' }
        }
    }

    private val EAN_L = arrayOf(
        "3211", "2221", "2122", "1411", "1132", "1231", "1114", "1312", "1213", "3112"
    )
    private val EAN_G = arrayOf(
        "1123", "1222", "2212", "1141", "2311", "1321", "4111", "2131", "3121", "2113"
    )
    private val EAN_R = arrayOf(
        "3211", "2221", "2122", "1411", "1132", "1231", "1114", "1312", "1213", "3112"
    )
    private val EAN_FIRST_DIGIT = arrayOf(
        "LLLLLL", "LLGLGG", "LLGGLG", "LLGGGL", "LGLLGG",
        "LGGLLG", "LGGGLL", "LGLGLG", "LGLGGL", "LGGLGL"
    )

    private val CODE39_PATTERNS = mapOf(
        "000110100" to '0', "100100001" to '1', "001100001" to '2', "101100000" to '3',
        "000110001" to '4', "100110000" to '5', "001110000" to '6', "000100101" to '7',
        "100100100" to '8', "001100100" to '9', "100001001" to 'A', "001001001" to 'B',
        "101001000" to 'C', "000011001" to 'D', "100011000" to 'E', "001011000" to 'F',
        "000001101" to 'G', "100001100" to 'H', "001001100" to 'I', "000011100" to 'J',
        "100000011" to 'K', "001000011" to 'L', "101000010" to 'M', "000010011" to 'N',
        "100010010" to 'O', "001010010" to 'P', "000000111" to 'Q', "100000110" to 'R',
        "001000110" to 'S', "000010110" to 'T', "110000001" to 'U', "011000001" to 'V',
        "111000000" to 'W', "010010001" to 'X', "110010000" to 'Y', "011010000" to 'Z',
        "010000101" to '-', "110000100" to '.', "011000100" to ' ', "010101000" to '$',
        "010100010" to '/', "010001010" to '+', "000101010" to '%', "010010100" to '*'
    )

    /**
     * Full-frame multi-orientation scan across the entire NV21 luminance plane.
     * Prioritizes center lines for low latency, then expands across 8%–92% vertically,
     * horizontally, and along angled diagonals. Returns immediately on 2 matching hits
     * inside the same frame for snappy, zero-lag scanning.
     */
    fun decodeNv21(data: ByteArray, width: Int, height: Int): ScanResult? {
        if (width < 80 || height < 80 || data.size < width * height) return null

        val hLine = IntArray(width)
        val vLine = IntArray(height)
        val diagCap = (hypot(width.toDouble(), height.toDouble())).toInt() + 4
        val dLine = IntArray(diagCap)
        val counts = HashMap<String, Int>(4)
        var bestFormat = "CODE 128"
        var firstHitCode: String? = null

        fun record(hit: Pair<String, String>): ScanResult? {
            val code = hit.first
            val fmt = hit.second
            val n = (counts[code] ?: 0) + 1
            counts[code] = n
            if (firstHitCode == null) {
                firstHitCode = code
                bestFormat = fmt
            }
            if (n >= 2) {
                return ScanResult(code, fmt, n)
            }
            return null
        }

        // 1. Full-width vertical columns (covers 8%..92% across frame — portrait phone natural orientation)
        val colFracs = floatArrayOf(
            0.50f, 0.43f, 0.57f, 0.35f, 0.65f, 0.27f, 0.73f,
            0.19f, 0.81f, 0.12f, 0.88f, 0.08f, 0.92f
        )
        for (fx in colFracs) {
            val x = (fx * width).toInt().coerceIn(1, width - 2)
            for (y in 0 until height) {
                val r = y * width
                vLine[y] = (
                    (data[r + x - 1].toInt() and 0xFF) +
                        (data[r + x].toInt() and 0xFF) * 2 +
                        (data[r + x + 1].toInt() and 0xFF)
                    ) shr 2
            }
            decodeLineMultiPass(vLine, height)?.let { hit ->
                record(hit)?.let { return it }
            }
        }

        // 2. Full-height horizontal rows (covers 8%..92% top to bottom — landscape/rotated stickers)
        val rowFracs = floatArrayOf(
            0.50f, 0.42f, 0.58f, 0.34f, 0.66f, 0.25f, 0.75f,
            0.17f, 0.83f, 0.10f, 0.90f
        )
        for (fy in rowFracs) {
            val y = (fy * height).toInt().coerceIn(1, height - 2)
            val rPrev = (y - 1) * width
            val rCur = y * width
            val rNext = (y + 1) * width
            for (x in 0 until width) {
                hLine[x] = (
                    (data[rPrev + x].toInt() and 0xFF) +
                        (data[rCur + x].toInt() and 0xFF) * 2 +
                        (data[rNext + x].toInt() and 0xFF)
                    ) shr 2
            }
            decodeLineMultiPass(hLine, width)?.let { hit ->
                record(hit)?.let { return it }
            }
        }

        // 3. Angled diagonal scanlines (handles tilted / handheld barcodes up to ~35 deg)
        val diagonals = arrayOf(
            floatArrayOf(0.05f, 0.18f, 0.95f, 0.82f),
            floatArrayOf(0.05f, 0.82f, 0.95f, 0.18f),
            floatArrayOf(0.22f, 0.04f, 0.78f, 0.96f),
            floatArrayOf(0.78f, 0.04f, 0.22f, 0.96f),
            floatArrayOf(0.04f, 0.35f, 0.96f, 0.65f),
            floatArrayOf(0.04f, 0.65f, 0.96f, 0.35f)
        )
        for (seg in diagonals) {
            val len = sampleLine(data, width, height, seg[0], seg[1], seg[2], seg[3], dLine)
            if (len >= 80) {
                decodeLineMultiPass(dLine, len)?.let { hit ->
                    record(hit)?.let { return it }
                }
            }
        }

        // 4. Blur-recovery stage (runs only when fast passes miss):
        //    7-pixel perpendicular strip averaging + 1D unsharp-mask sharpening + soft contrast
        //    + checksum-guarded fuzzy Code 128 edge recovery for fixed-focus / low-MP tablets.
        val maxLen = maxOf(width, height)
        val sharpBuf = IntArray(maxLen)
        val blurFracs = floatArrayOf(0.50f, 0.38f, 0.62f, 0.27f, 0.73f)
        val halfStrip = 3 // 7 parallel pixels averaged perpendicular to bar direction

        for (fx in blurFracs) {
            val x = (fx * width).toInt().coerceIn(halfStrip, width - 1 - halfStrip)
            for (y in 0 until height) {
                val r = y * width
                var sum = 0
                for (dx in -halfStrip..halfStrip) sum += (data[r + x + dx].toInt() and 0xFF)
                vLine[y] = sum / 7
            }
            decodeLineBlurRecovery(vLine, height, sharpBuf)?.let { hit ->
                record(hit)?.let { return it }
            }
        }

        for (fy in blurFracs) {
            val y = (fy * height).toInt().coerceIn(halfStrip, height - 1 - halfStrip)
            for (x in 0 until width) {
                var sum = 0
                for (dy in -halfStrip..halfStrip) sum += (data[(y + dy) * width + x].toInt() and 0xFF)
                hLine[x] = sum / 7
            }
            decodeLineBlurRecovery(hLine, width, sharpBuf)?.let { hit ->
                record(hit)?.let { return it }
            }
        }

        val single = firstHitCode ?: return null
        return ScanResult(single, bestFormat, counts[single] ?: 1)
    }

    private fun decodeLineBlurRecovery(lum: IntArray, len: Int, sharpBuf: IntArray): Pair<String, String>? {
        var gMin = 255
        var gMax = 0
        var k = 0
        while (k < len) {
            val v = lum[k]
            if (v < gMin) gMin = v
            if (v > gMax) gMax = v
            k += 3
        }
        val contrast = gMax - gMin
        if (contrast < 16) return null

        // Raw denoised strip with soft hysteresis + fuzzy checksum-guarded Code 128
        val wTight = (len / 22).coerceIn(10, 32)
        decodeWithWindow(lum, len, wTight, 2, allowFuzzy = true)?.let { return it }
        val wMid = (len / 13).coerceIn(16, 56)
        decodeWithWindow(lum, len, wMid, 3, allowFuzzy = true)?.let { return it }

        // 1D Unsharp-mask sharpening (pulls merged blurry bar edges apart)
        unsharp1D(lum, len, sharpBuf, strengthNumerator = 3, strengthDenominator = 2)
        decodeWithWindow(sharpBuf, len, wMid, 3, allowFuzzy = true)?.let { return it }
        decodeWithWindow(sharpBuf, len, wTight, 2, allowFuzzy = true)?.let { return it }

        // Stronger sharpening pass for heavy defocus on 3.15MP fixed-focus lenses
        unsharp1D(lum, len, sharpBuf, strengthNumerator = 5, strengthDenominator = 2)
        decodeWithWindow(sharpBuf, len, wMid, 4, allowFuzzy = true)?.let { return it }
        decodeWithWindow(sharpBuf, len, wTight, 1, allowFuzzy = true)?.let { return it }
        return null
    }

    private fun unsharp1D(src: IntArray, len: Int, out: IntArray, strengthNumerator: Int, strengthDenominator: Int) {
        if (len < 7) {
            System.arraycopy(src, 0, out, 0, len)
            return
        }
        for (i in 0 until len) {
            val i0 = (i - 2).coerceAtLeast(0)
            val i1 = (i - 1).coerceAtLeast(0)
            val i3 = (i + 1).coerceAtMost(len - 1)
            val i4 = (i + 2).coerceAtMost(len - 1)
            val smooth = (src[i0] + src[i1] * 2 + src[i] * 2 + src[i3] * 2 + src[i4]) shr 3
            val diff = src[i] - smooth
            val sharpened = src[i] + (diff * strengthNumerator) / strengthDenominator
            out[i] = sharpened.coerceIn(0, 255)
        }
    }

    private fun sampleLine(
        data: ByteArray,
        w: Int,
        h: Int,
        x0f: Float,
        y0f: Float,
        x1f: Float,
        y1f: Float,
        out: IntArray
    ): Int {
        val x0 = x0f * (w - 1)
        val y0 = y0f * (h - 1)
        val x1 = x1f * (w - 1)
        val y1 = y1f * (h - 1)
        val dx = x1 - x0
        val dy = y1 - y0
        val steps = hypot(dx.toDouble(), dy.toDouble()).toInt().coerceAtMost(out.size - 1)
        if (steps < 60) return 0
        val inv = 1f / steps.toFloat()
        for (i in 0 until steps) {
            val t = i * inv
            val px = (x0 + dx * t).roundToInt().coerceIn(0, w - 1)
            val py = (y0 + dy * t).roundToInt().coerceIn(0, h - 1)
            out[i] = data[py * w + px].toInt() and 0xFF
        }
        return steps
    }

    private fun decodeLineMultiPass(lum: IntArray, len: Int): Pair<String, String>? {
        // Quick flat-region reject
        var gMin = 255
        var gMax = 0
        var k = 0
        while (k < len) {
            val v = lum[k]
            if (v < gMin) gMin = v
            if (v > gMax) gMax = v
            k += 3
        }
        val contrast = gMax - gMin
        if (contrast < 28) return null

        // Pass 1: Standard balanced local window
        val w1 = (len / 13).coerceIn(16, 56)
        decodeWithWindow(lum, len, w1, 6)?.let { return it }

        // Pass 2: Tighter window + sensitive hysteresis for glossy glare, shadows & low light
        val w2 = (len / 24).coerceIn(10, 30)
        decodeWithWindow(lum, len, w2, 3)?.let { return it }

        // Pass 3: Wider window for very close/large barcodes
        if (contrast >= 45 && len > 240) {
            val w3 = (len / 8).coerceIn(36, 92)
            decodeWithWindow(lum, len, w3, 8)?.let { return it }
        }
        return null
    }

    private fun decodeWithWindow(
        lum: IntArray,
        len: Int,
        halfWin: Int,
        bias: Int,
        allowFuzzy: Boolean = false
    ): Pair<String, String>? {
        val runs = extractRunsAdaptive(lum, len, halfWin, bias) ?: return null
        if (runs.size < 20) return null

        decodeFromRuns(runs, allowFuzzy)?.let { return it }

        // Reversed (upside-down) scan, preserving index 0 as a DARK bar
        val dropFirst = if ((runs.size and 1) == 0) 1 else 0
        val revLen = runs.size - dropFirst
        if (revLen < 20) return null
        val rev = IntArray(revLen)
        for (i in 0 until revLen) rev[i] = runs[runs.size - 1 - dropFirst - i]
        return decodeFromRuns(rev, allowFuzzy)
    }

    private fun decodeFromRuns(runs: IntArray, allowFuzzy: Boolean = false): Pair<String, String>? {
        decodeCode128(runs, allowFuzzy)?.let { return it to "CODE 128" }
        decodeEan13(runs)?.let { return it to "EAN-13" }
        decodeCode39(runs)?.let { return it to "CODE 39" }
        return null
    }

    private fun extractRunsAdaptive(lum: IntArray, len: Int, halfWin: Int, bias: Int): IntArray? {
        val prefix = IntArray(len + 1)
        for (idx in 0 until len) prefix[idx + 1] = prefix[idx] + lum[idx]

        val out = IntArray(len)
        var runCount = 0
        var started = false
        var currentIsBar = false
        var curLen = 0
        var prevAvg = 128

        for (idx in 0 until len) {
            val lo = (idx - halfWin).coerceAtLeast(0)
            val hi = (idx + halfWin + 1).coerceAtMost(len)
            val localMean = (prefix[hi] - prefix[lo]) / (hi - lo)
            val v = lum[idx]
            val isBar = when {
                v < localMean - bias -> true
                v > localMean + bias -> false
                else -> if (started) currentIsBar else (v < prevAvg)
            }
            prevAvg = localMean

            if (!started) {
                if (isBar && idx > 2) {
                    started = true
                    currentIsBar = true
                    curLen = 1
                }
            } else {
                if (isBar == currentIsBar) {
                    curLen++
                } else {
                    if (runCount < out.size) out[runCount++] = curLen
                    currentIsBar = isBar
                    curLen = 1
                }
            }
        }
        if (started && curLen > 0 && runCount < out.size) out[runCount++] = curLen
        if (runCount < 20) return null
        return out.copyOf(runCount)
    }

    private fun quantizeGroup(runs: IntArray, start: Int, count: Int, totalModules: Int): String? {
        var sum = 0
        for (i in 0 until count) sum += runs[start + i]
        if (sum < totalModules) return null
        val unit = sum.toFloat() / totalModules.toFloat()
        val sb = StringBuilder(count)
        var acc = 0
        for (i in 0 until count) {
            val w = ((runs[start + i] / unit) + 0.5f).toInt()
            if (w < 1 || w > 4) return null
            acc += w
            sb.append(('0'.code + w).toChar())
        }
        return if (acc == totalModules) sb.toString() else null
    }

    private fun matchClosestCode128(runs: IntArray, start: Int, maxErr: Float = 1.45f): Int? {
        var sum = 0
        for (i in 0 until 6) sum += runs[start + i]
        if (sum < 6) return null
        val scale = 11f / sum.toFloat()
        var bestCode = -1
        var bestErr = maxErr
        for (code in 0..105) {
            val pat = CODE128_WIDTHS[code]
            var err = 0f
            for (i in 0 until 6) {
                err += abs(runs[start + i] * scale - pat[i])
                if (err >= bestErr) break
            }
            if (err < bestErr) {
                bestErr = err
                bestCode = code
            }
        }
        return if (bestCode >= 0) bestCode else null
    }

    private fun decodeCode128(runs: IntArray, allowFuzzy: Boolean = false): String? {
        val maxStart = runs.size - 25
        var pos = 0
        while (pos <= maxStart) {
            if ((pos and 1) == 0) {
                val pat = quantizeGroup(runs, pos, 6, 11)
                var startCode = if (pat != null) CODE128_MAP[pat] else null
                if (startCode == null && allowFuzzy) {
                    val c = matchClosestCode128(runs, pos, 1.2f)
                    if (c == 103 || c == 104 || c == 105) startCode = c
                }
                if (startCode == 103 || startCode == 104 || startCode == 105) {
                    tryReadCode128From(runs, pos, startCode, allowFuzzy)?.let { return it }
                }
            }
            pos++
        }
        return null
    }

    private fun tryReadCode128From(
        runs: IntArray,
        startPos: Int,
        startCode: Int,
        allowFuzzy: Boolean = false
    ): String? {
        var refSum = 0
        for (i in 0 until 6) refSum += runs[startPos + i]
        val expectedUnit = refSum / 11f
        val minUnit = if (allowFuzzy) 0.55f else 0.65f
        if (expectedUnit < minUnit) return null

        val minRatio = if (allowFuzzy) 7.2f else 7.8f
        val maxRatio = if (allowFuzzy) 15.5f else 14.5f

        val codes = ArrayList<Int>(24)
        codes.add(startCode)
        var idx = startPos + 6
        var sawStop = false

        while (idx + 6 <= runs.size) {
            if (idx + 7 <= runs.size) {
                var stopSum = 0
                for (i in 0 until 7) stopSum += runs[idx + i]
                val stopRatio = stopSum / expectedUnit
                if (stopRatio in 9.5f..17.2f) {
                    val stopPat = quantizeGroup(runs, idx, 7, 13)
                    if (stopPat == "2331112") {
                        sawStop = true
                        break
                    } else if (allowFuzzy) {
                        val scale = 13f / stopSum.toFloat()
                        val target = intArrayOf(2, 3, 3, 1, 1, 1, 2)
                        var err = 0f
                        for (i in 0 until 7) err += abs(runs[idx + i] * scale - target[i])
                        if (err < 1.6f) {
                            sawStop = true
                            break
                        }
                    }
                }
            }
            var symSum = 0
            for (i in 0 until 6) symSum += runs[idx + i]
            val ratio = symSum / expectedUnit
            if (ratio < minRatio || ratio > maxRatio) return null

            val pat = quantizeGroup(runs, idx, 6, 11)
            val v = (if (pat != null) CODE128_MAP[pat] else null)
                ?: (if (allowFuzzy) matchClosestCode128(runs, idx) else null)
                ?: return null
            codes.add(v)
            idx += 6
            if (codes.size > 48) return null
        }

        if (!sawStop || codes.size < 3) return null

        val checkVal = codes[codes.size - 1]
        var sum = codes[0]
        for (i in 1 until codes.size - 1) sum += codes[i] * i
        if (sum % 103 != checkVal) return null

        var set = when (startCode) {
            103 -> 'A'
            104 -> 'B'
            else -> 'C'
        }
        val sb = StringBuilder()
        var i = 1
        while (i < codes.size - 1) {
            val c = codes[i]
            when (set) {
                'A' -> when {
                    c <= 63 -> sb.append((c + 32).toChar())
                    c == 99 -> set = 'C'
                    c == 100 -> set = 'B'
                    c == 98 && i + 1 < codes.size - 1 -> {
                        val next = codes[++i]
                        if (next <= 94) sb.append((next + 32).toChar())
                    }
                }
                'B' -> when {
                    c <= 94 -> sb.append((c + 32).toChar())
                    c == 99 -> set = 'C'
                    c == 101 -> set = 'A'
                    c == 98 && i + 1 < codes.size - 1 -> {
                        val next = codes[++i]
                        if (next <= 63) sb.append((next + 32).toChar())
                    }
                }
                'C' -> when {
                    c in 0..99 -> {
                        if (c < 10) sb.append('0')
                        sb.append(c)
                    }
                    c == 100 -> set = 'B'
                    c == 101 -> set = 'A'
                }
            }
            i++
        }
        val text = sb.toString().trim()
        return if (text.isNotEmpty()) text else null
    }

    private fun decodeEan13(runs: IntArray): String? {
        val need = 59
        if (runs.size < need) return null
        val maxStart = runs.size - need
        var pos = 0
        while (pos <= maxStart) {
            if ((pos and 1) == 0) {
                tryReadEan13From(runs, pos)?.let { return it }
            }
            pos++
        }
        return null
    }

    private fun tryReadEan13From(runs: IntArray, startPos: Int): String? {
        val s0 = runs[startPos]
        val s1 = runs[startPos + 1]
        val s2 = runs[startPos + 2]
        val guardAvg = (s0 + s1 + s2) / 3f
        if (guardAvg < 0.65f) return null
        if (abs(s0 - guardAvg) > guardAvg * 0.72f ||
            abs(s1 - guardAvg) > guardAvg * 0.72f ||
            abs(s2 - guardAvg) > guardAvg * 0.72f
        ) return null

        var midSum = 0
        for (i in 0 until 5) midSum += runs[startPos + 27 + i]
        val midAvg = midSum / 5f
        if (midAvg < guardAvg * 0.50f || midAvg > guardAvg * 1.80f) return null

        val endAvg = (runs[startPos + 56] + runs[startPos + 57] + runs[startPos + 58]) / 3f
        if (endAvg < guardAvg * 0.50f || endAvg > guardAvg * 1.80f) return null

        val paritySb = StringBuilder(6)
        val digits = IntArray(13)

        for (d in 0 until 6) {
            val pat = quantizeGroup(runs, startPos + 3 + d * 4, 4, 7) ?: return null
            val idxL = EAN_L.indexOf(pat)
            if (idxL >= 0) {
                digits[d + 1] = idxL
                paritySb.append('L')
            } else {
                val idxG = EAN_G.indexOf(pat)
                if (idxG >= 0) {
                    digits[d + 1] = idxG
                    paritySb.append('G')
                } else return null
            }
        }

        val firstDigit = EAN_FIRST_DIGIT.indexOf(paritySb.toString())
        if (firstDigit < 0) return null
        digits[0] = firstDigit

        for (d in 0 until 6) {
            val pat = quantizeGroup(runs, startPos + 32 + d * 4, 4, 7) ?: return null
            val idxR = EAN_R.indexOf(pat)
            if (idxR < 0) return null
            digits[d + 7] = idxR
        }

        var sum = 0
        for (i in 0 until 12) sum += digits[i] * if (i % 2 == 0) 1 else 3
        val expectedCheck = (10 - (sum % 10)) % 10
        if (digits[12] != expectedCheck) return null

        val out = StringBuilder(13)
        for (d in digits) out.append(d)
        return out.toString()
    }

    private fun decodeCode39(runs: IntArray): String? {
        val minRuns = 29
        if (runs.size < minRuns) return null
        var pos = 0
        while (pos <= runs.size - minRuns) {
            if ((pos and 1) == 0 && matchCode39Char(runs, pos) == '*') {
                readCode39From(runs, pos)?.let { return it }
            }
            pos++
        }
        return null
    }

    private fun matchCode39Char(runs: IntArray, start: Int): Char? {
        if (start + 9 > runs.size) return null
        var minW = Int.MAX_VALUE
        var maxW = 0
        for (i in 0 until 9) {
            val w = runs[start + i]
            if (w < minW) minW = w
            if (w > maxW) maxW = w
        }
        if (maxW < minW * 1.40f) return null
        val threshold = (minW + maxW) * 0.5f
        val sb = StringBuilder(9)
        var wideCount = 0
        for (i in 0 until 9) {
            if (runs[start + i] > threshold) {
                sb.append('1')
                wideCount++
            } else {
                sb.append('0')
            }
        }
        return if (wideCount == 3) CODE39_PATTERNS[sb.toString()] else null
    }

    private fun readCode39From(runs: IntArray, startPos: Int): String? {
        val sb = StringBuilder()
        var idx = startPos + 10
        while (idx + 9 <= runs.size) {
            val ch = matchCode39Char(runs, idx) ?: return null
            if (ch == '*') {
                val text = sb.toString().trim()
                return if (text.length >= 2) text else null
            }
            sb.append(ch)
            idx += 10
            if (sb.length > 32) return null
        }
        return null
    }
}
