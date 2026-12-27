package com.asfi.telecom.admin.util

import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * High-speed, zero-allocation pure-Kotlin barcode decoder for Android 4.1.2 (API 16+).
 * Optimized for shop Code 128B labels with:
 * - Instant 1-hit lock on exact Mod-103 checksum-valid Code 128B reads.
 * - Reusable scratch workspace (zero per-frame array allocations / GC pauses).
 * - Interleaved center-first horizontal + vertical scanlines (fast on both phones and landscape tablets).
 * - Blur recovery using 7px perpendicular strip averaging, 1D unsharp-mask sharpening,
 *   AND a 1D gradient (derivative peak-valley) edge detector for soft fixed-focus lenses.
 * - Checksum-guarded fuzzy Code 128B recovery (instant 1-hit if SKU exists in local catalog).
 * - EAN-13 and Code 39 fallback support.
 */
object BarcodeDecoder {

    data class ScanResult(
        val code: String,
        val format: String,
        val hits: Int,
        val exact: Boolean = true
    )

    private class Workspace {
        var hLine = IntArray(0)
        var vLine = IntArray(0)
        var dLine = IntArray(0)
        var sharpBuf = IntArray(0)
        var gradBuf = IntArray(0)
        var prefix = IntArray(0)
        var runs = IntArray(0)
        var revRuns = IntArray(0)
        val counts = HashMap<String, Int>(8)

        fun ensureCapacity(width: Int, height: Int) {
            val maxDim = maxOf(width, height)
            val diagCap = hypot(width.toDouble(), height.toDouble()).toInt() + 8
            if (hLine.size < width) hLine = IntArray(width)
            if (vLine.size < height) vLine = IntArray(height)
            if (dLine.size < diagCap) dLine = IntArray(diagCap)
            if (sharpBuf.size < diagCap) sharpBuf = IntArray(diagCap)
            if (gradBuf.size < diagCap) gradBuf = IntArray(diagCap)
            if (prefix.size < diagCap + 2) prefix = IntArray(diagCap + 2)
            if (runs.size < diagCap) runs = IntArray(diagCap)
            if (revRuns.size < diagCap) revRuns = IntArray(diagCap)
            if (maxDim < 0) return
        }
    }

    private val localWorkspace = object : ThreadLocal<Workspace>() {
        override fun initialValue(): Workspace = Workspace()
    }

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

    private val STOP_TARGET = intArrayOf(2, 3, 3, 1, 1, 1, 2)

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

    private val CENTER_FRACS = floatArrayOf(0.50f, 0.43f, 0.57f, 0.36f, 0.64f)
    private val OUTER_FRACS_A = floatArrayOf(0.28f, 0.72f, 0.16f, 0.84f)
    private val OUTER_FRACS_B = floatArrayOf(0.22f, 0.78f, 0.10f, 0.90f)
    private val THOUGH_GRID_FRACS = floatArrayOf(
        0.50f, 0.46f, 0.54f, 0.42f, 0.58f, 0.38f, 0.62f, 0.34f, 0.66f,
        0.30f, 0.70f, 0.25f, 0.75f, 0.20f, 0.80f, 0.15f, 0.85f, 0.10f, 0.90f
    )
    private val DIAG_SEGMENTS = arrayOf(
        floatArrayOf(0.05f, 0.18f, 0.95f, 0.82f),
        floatArrayOf(0.05f, 0.82f, 0.95f, 0.18f),
        floatArrayOf(0.20f, 0.04f, 0.80f, 0.96f),
        floatArrayOf(0.80f, 0.04f, 0.20f, 0.96f),
        floatArrayOf(0.04f, 0.35f, 0.96f, 0.65f),
        floatArrayOf(0.04f, 0.65f, 0.96f, 0.35f),
        floatArrayOf(0.08f, 0.08f, 0.92f, 0.92f),
        floatArrayOf(0.08f, 0.92f, 0.92f, 0.08f)
    )

    private data class LineHit(val code: String, val format: String, val exact: Boolean)

    /**
     * Decodes a luminance plane (NV21 frame or grayscale array from an HD still photo).
     * Exact Mod-103 Code 128B matches and catalog-verified fuzzy Code 128B matches return immediately!
     */
    fun decodeNv21(
        data: ByteArray,
        width: Int,
        height: Int,
        knownSkus: Set<String> = emptySet(),
        frameIndex: Int = 0,
        thorough: Boolean = false
    ): ScanResult? {
        if (width < 80 || height < 80 || data.size < width * height) return null

        val ws = localWorkspace.get() ?: Workspace()
        ws.ensureCapacity(width, height)
        ws.counts.clear()

        var bestFormat = "CODE 128"
        var firstHitCode: String? = null
        var firstHitExact = false

        fun accept(hit: LineHit): ScanResult? {
            // Instant 1-hit lock on exact Mod-103 Code 128B!
            if (hit.exact && hit.format == "CODE 128" && hit.code.length >= 2) {
                return ScanResult(hit.code, hit.format, hits = 2, exact = true)
            }
            // Instant 1-hit lock on checksum-valid fuzzy Code 128B that matches a real shop SKU!
            if (hit.format == "CODE 128" && knownSkus.isNotEmpty() &&
                hit.code.uppercase(Locale.US) in knownSkus
            ) {
                return ScanResult(hit.code, hit.format, hits = 2, exact = true)
            }
            // Exact EAN-13 (strict mod-10 + parity) can also lock instantly on thorough HD shots
            if (thorough && hit.exact && hit.format == "EAN-13") {
                return ScanResult(hit.code, hit.format, hits = 2, exact = true)
            }
            val n = (ws.counts[hit.code] ?: 0) + 1
            ws.counts[hit.code] = n
            if (firstHitCode == null) {
                firstHitCode = hit.code
                bestFormat = hit.format
                firstHitExact = hit.exact
            }
            if (n >= 2) {
                return ScanResult(hit.code, hit.format, hits = n, exact = hit.exact)
            }
            return null
        }

        val checkOtherFormats = thorough || ((frameIndex and 1) == 0)

        // Stage 1: Fast interleaved center H + V (3px weighted strip, Code 128B prioritized)
        val fastFracs = if (thorough) THOUGH_GRID_FRACS else CENTER_FRACS
        for (f in fastFracs) {
            fillRowWeighted3(data, width, height, f, ws.hLine)
            decodeFastPasses(ws.hLine, width, ws, checkOtherFormats)?.let { hit ->
                accept(hit)?.let { return it }
            }
            fillColWeighted3(data, width, height, f, ws.vLine)
            decodeFastPasses(ws.vLine, height, ws, checkOtherFormats)?.let { hit ->
                accept(hit)?.let { return it }
            }
        }

        // Stage 2: Outer band (cycled across frames during live preview so CPU stays snappy)
        if (!thorough) {
            val outerFracs = if ((frameIndex and 1) == 0) OUTER_FRACS_A else OUTER_FRACS_B
            for (f in outerFracs) {
                fillRowWeighted3(data, width, height, f, ws.hLine)
                decodeFastPasses(ws.hLine, width, ws, checkOtherFormats = true)?.let { hit ->
                    accept(hit)?.let { return it }
                }
                fillColWeighted3(data, width, height, f, ws.vLine)
                decodeFastPasses(ws.vLine, height, ws, checkOtherFormats = true)?.let { hit ->
                    accept(hit)?.let { return it }
                }
            }
        }

        // Stage 3: Angled diagonals (tilted handheld labels)
        val diagCount = if (thorough) DIAG_SEGMENTS.size else 3
        val diagStart = if (thorough) 0 else ((frameIndex * 3) % DIAG_SEGMENTS.size)
        for (k in 0 until diagCount) {
            val seg = DIAG_SEGMENTS[(diagStart + k) % DIAG_SEGMENTS.size]
            val len = sampleLine(data, width, height, seg[0], seg[1], seg[2], seg[3], ws.dLine)
            if (len >= 80) {
                decodeFastPasses(ws.dLine, len, ws, checkOtherFormats = true)?.let { hit ->
                    accept(hit)?.let { return it }
                }
                if (thorough) {
                    decodeBlurRecovery(ws.dLine, len, ws)?.let { hit ->
                        accept(hit)?.let { return it }
                    }
                }
            }
        }

        // Stage 4: Blur-recovery (7px perpendicular strip average + 1D sharpening + 1D gradient edges)
        val blurFracs = if (thorough) THOUGH_GRID_FRACS else floatArrayOf(0.50f, 0.40f, 0.60f, 0.30f, 0.70f)
        val halfStrip = if (thorough) 4 else 3 // 9px strip on HD photo, 7px strip on live preview
        for (f in blurFracs) {
            fillRowStrip(data, width, height, f, halfStrip, ws.hLine)
            decodeBlurRecovery(ws.hLine, width, ws)?.let { hit ->
                accept(hit)?.let { return it }
            }
            fillColStrip(data, width, height, f, halfStrip, ws.vLine)
            decodeBlurRecovery(ws.vLine, height, ws)?.let { hit ->
                accept(hit)?.let { return it }
            }
        }

        val single = firstHitCode ?: return null
        return ScanResult(single, bestFormat, hits = ws.counts[single] ?: 1, exact = firstHitExact)
    }

    private fun fillRowWeighted3(data: ByteArray, w: Int, h: Int, fy: Float, out: IntArray) {
        val y = (fy * h).toInt().coerceIn(1, h - 2)
        val rPrev = (y - 1) * w
        val rCur = y * w
        val rNext = (y + 1) * w
        for (x in 0 until w) {
            out[x] = (
                (data[rPrev + x].toInt() and 0xFF) +
                    ((data[rCur + x].toInt() and 0xFF) shl 1) +
                    (data[rNext + x].toInt() and 0xFF)
                ) shr 2
        }
    }

    private fun fillColWeighted3(data: ByteArray, w: Int, h: Int, fx: Float, out: IntArray) {
        val x = (fx * w).toInt().coerceIn(1, w - 2)
        var r = 0
        for (y in 0 until h) {
            out[y] = (
                (data[r + x - 1].toInt() and 0xFF) +
                    ((data[r + x].toInt() and 0xFF) shl 1) +
                    (data[r + x + 1].toInt() and 0xFF)
                ) shr 2
            r += w
        }
    }

    private fun fillRowStrip(data: ByteArray, w: Int, h: Int, fy: Float, half: Int, out: IntArray) {
        val y = (fy * h).toInt().coerceIn(half, h - 1 - half)
        val count = half * 2 + 1
        for (x in 0 until w) {
            var sum = 0
            var rowOff = (y - half) * w + x
            for (dy in -half..half) {
                sum += data[rowOff].toInt() and 0xFF
                rowOff += w
            }
            out[x] = sum / count
        }
    }

    private fun fillColStrip(data: ByteArray, w: Int, h: Int, fx: Float, half: Int, out: IntArray) {
        val x = (fx * w).toInt().coerceIn(half, w - 1 - half)
        val count = half * 2 + 1
        var r = 0
        for (y in 0 until h) {
            var sum = 0
            var idx = r + x - half
            for (dx in -half..half) {
                sum += data[idx++].toInt() and 0xFF
            }
            out[y] = sum / count
            r += w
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

    private fun decodeFastPasses(
        lum: IntArray,
        len: Int,
        ws: Workspace,
        checkOtherFormats: Boolean
    ): LineHit? {
        var gMin = 255
        var gMax = 0
        var k = 0
        while (k < len) {
            val v = lum[k]
            if (v < gMin) gMin = v
            if (v > gMax) gMax = v
            k += 4
        }
        val contrast = gMax - gMin
        if (contrast < 24) return null

        val w1 = (len / 13).coerceIn(14, 60)
        decodeWithAdaptive(lum, len, w1, 6, ws, allowFuzzy = false, checkOtherFormats)?.let { return it }

        val w2 = (len / 24).coerceIn(10, 32)
        decodeWithAdaptive(lum, len, w2, 3, ws, allowFuzzy = false, checkOtherFormats)?.let { return it }

        if (contrast >= 45 && len > 320) {
            val w3 = (len / 8).coerceIn(36, 96)
            decodeWithAdaptive(lum, len, w3, 8, ws, allowFuzzy = false, checkOtherFormats)?.let { return it }
        }
        return null
    }

    private fun decodeBlurRecovery(lum: IntArray, len: Int, ws: Workspace): LineHit? {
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
        if (contrast < 14) return null

        // Pass A: 1D gradient peak-valley edge detector (excels when soft blur hides narrow bars)
        decodeWithGradient(lum, len, contrast, ws)?.let { return it }

        // Pass B: Soft adaptive thresholding on denoised strip
        val wMid = (len / 13).coerceIn(14, 60)
        val wTight = (len / 22).coerceIn(10, 34)
        decodeWithAdaptive(lum, len, wTight, 2, ws, allowFuzzy = true, checkOtherFormats = true)?.let { return it }
        decodeWithAdaptive(lum, len, wMid, 3, ws, allowFuzzy = true, checkOtherFormats = true)?.let { return it }

        // Pass C: 1D Unsharp-mask sharpening (3/2 strength)
        unsharp1D(lum, len, ws.sharpBuf, 3, 2)
        decodeWithAdaptive(ws.sharpBuf, len, wMid, 3, ws, allowFuzzy = true, checkOtherFormats = false)?.let { return it }
        decodeWithAdaptive(ws.sharpBuf, len, wTight, 2, ws, allowFuzzy = true, checkOtherFormats = false)?.let { return it }
        decodeWithGradient(ws.sharpBuf, len, contrast, ws)?.let { return it }

        // Pass D: Stronger sharpening (5/2 strength) for heavy fixed-focus blur
        unsharp1D(lum, len, ws.sharpBuf, 5, 2)
        decodeWithAdaptive(ws.sharpBuf, len, wMid, 4, ws, allowFuzzy = true, checkOtherFormats = false)?.let { return it }
        decodeWithAdaptive(ws.sharpBuf, len, wTight, 1, ws, allowFuzzy = true, checkOtherFormats = false)?.let { return it }
        return null
    }

    private fun unsharp1D(src: IntArray, len: Int, out: IntArray, num: Int, den: Int) {
        if (len < 7) {
            System.arraycopy(src, 0, out, 0, len)
            return
        }
        for (i in 0 until len) {
            val i0 = (i - 2).coerceAtLeast(0)
            val i1 = (i - 1).coerceAtLeast(0)
            val i3 = (i + 1).coerceAtMost(len - 1)
            val i4 = (i + 2).coerceAtMost(len - 1)
            val smooth = (src[i0] + (src[i1] shl 1) + (src[i] shl 1) + (src[i3] shl 1) + src[i4]) shr 3
            val diff = src[i] - smooth
            out[i] = (src[i] + (diff * num) / den).coerceIn(0, 255)
        }
    }

    /**
     * 1D derivative peak-valley edge detector:
     * Detects bar↔space transitions directly from the sharpest falling/rising luminance slopes
     * rather than requiring blurred narrow bars to cross a global or local mean threshold.
     */
    private fun decodeWithGradient(lum: IntArray, len: Int, contrast: Int, ws: Workspace): LineHit? {
        if (len < 80) return null
        val g = ws.gradBuf
        var maxAbsG = 0
        for (i in 1 until len - 1) {
            val d = lum[i + 1] - lum[i - 1]
            g[i] = d
            val ad = if (d < 0) -d else d
            if (ad > maxAbsG) maxAbsG = ad
        }
        if (maxAbsG < 6) return null

        val threshLow = (contrast / 14).coerceIn(3, 14)
        val threshMid = (maxAbsG / 8).coerceIn(4, 22)

        decodeGradientRuns(g, len, threshLow, ws)?.let { return it }
        if (threshMid != threshLow) {
            decodeGradientRuns(g, len, threshMid, ws)?.let { return it }
        }
        return null
    }

    private fun decodeGradientRuns(g: IntArray, len: Int, minSlope: Int, ws: Workspace): LineHit? {
        val out = ws.runs
        var runCount = 0
        var lastEdge = -1
        var seekingFalling = true // start on a falling edge (bright→dark = bar start)
        var peakVal = 0
        var peakPos = -1

        for (i in 2 until len - 2) {
            val v = g[i]
            if (seekingFalling) {
                if (v < -minSlope) {
                    if (v < peakVal) {
                        peakVal = v
                        peakPos = i
                    }
                } else if (peakPos >= 0) {
                    if (lastEdge >= 0) {
                        val w = peakPos - lastEdge
                        if (w >= 1 && runCount < out.size) out[runCount++] = w
                    }
                    lastEdge = peakPos
                    peakPos = -1
                    peakVal = 0
                    seekingFalling = false
                }
            } else {
                if (v > minSlope) {
                    if (v > peakVal) {
                        peakVal = v
                        peakPos = i
                    }
                } else if (peakPos >= 0) {
                    if (lastEdge >= 0) {
                        val w = peakPos - lastEdge
                        if (w >= 1 && runCount < out.size) out[runCount++] = w
                    }
                    lastEdge = peakPos
                    peakPos = -1
                    peakVal = 0
                    seekingFalling = true
                }
            }
        }
        if (runCount < 22) return null

        // Forward (index 0 = bar)
        decodeFromRuns(out, runCount, allowFuzzy = true, checkOtherFormats = false, exactFlag = false)?.let { return it }
        // Reversed (upside-down)
        val dropFirst = if ((runCount and 1) == 0) 1 else 0
        val revLen = runCount - dropFirst
        if (revLen < 22) return null
        val rev = ws.revRuns
        val srcEnd = runCount - 1 - dropFirst
        for (i in 0 until revLen) rev[i] = out[srcEnd - i]
        return decodeFromRuns(rev, revLen, allowFuzzy = true, checkOtherFormats = false, exactFlag = false)
    }

    private fun decodeWithAdaptive(
        lum: IntArray,
        len: Int,
        halfWin: Int,
        bias: Int,
        ws: Workspace,
        allowFuzzy: Boolean,
        checkOtherFormats: Boolean
    ): LineHit? {
        val runCount = extractRunsAdaptive(lum, len, halfWin, bias, ws)
        if (runCount < 20) return null

        val exactFlag = !allowFuzzy
        decodeFromRuns(ws.runs, runCount, allowFuzzy, checkOtherFormats, exactFlag)?.let { return it }

        // Reversed (upside-down) scan, preserving index 0 as a DARK bar
        val dropFirst = if ((runCount and 1) == 0) 1 else 0
        val revLen = runCount - dropFirst
        if (revLen < 20) return null
        val rev = ws.revRuns
        val srcEnd = runCount - 1 - dropFirst
        for (i in 0 until revLen) rev[i] = ws.runs[srcEnd - i]
        return decodeFromRuns(rev, revLen, allowFuzzy, checkOtherFormats, exactFlag)
    }

    private fun decodeFromRuns(
        runs: IntArray,
        runCount: Int,
        allowFuzzy: Boolean,
        checkOtherFormats: Boolean,
        exactFlag: Boolean
    ): LineHit? {
        decodeCode128(runs, runCount, allowFuzzy)?.let {
            return LineHit(it, "CODE 128", exact = exactFlag)
        }
        if (checkOtherFormats) {
            decodeEan13(runs, runCount)?.let { return LineHit(it, "EAN-13", exact = exactFlag) }
            decodeCode39(runs, runCount)?.let { return LineHit(it, "CODE 39", exact = exactFlag) }
        }
        return null
    }

    private fun extractRunsAdaptive(lum: IntArray, len: Int, halfWin: Int, bias: Int, ws: Workspace): Int {
        val prefix = ws.prefix
        prefix[0] = 0
        for (idx in 0 until len) prefix[idx + 1] = prefix[idx] + lum[idx]

        val out = ws.runs
        var runCount = 0
        var started = false
        var currentIsBar = false
        var curLen = 0
        var prevAvg = 128

        for (idx in 0 until len) {
            val lo = if (idx > halfWin) idx - halfWin else 0
            val hi = if (idx + halfWin + 1 < len) idx + halfWin + 1 else len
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
        return runCount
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

    private fun decodeCode128(runs: IntArray, runCount: Int, allowFuzzy: Boolean): String? {
        val maxStart = runCount - 25
        var pos = 0
        while (pos <= maxStart) {
            if ((pos and 1) == 0) {
                val pat = quantizeGroup(runs, pos, 6, 11)
                var startCode = if (pat != null) CODE128_MAP[pat] else null
                if (startCode == null && allowFuzzy) {
                    val c = matchClosestCode128(runs, pos, 1.25f)
                    if (c == 103 || c == 104 || c == 105) startCode = c
                }
                if (startCode == 103 || startCode == 104 || startCode == 105) {
                    tryReadCode128From(runs, runCount, pos, startCode, allowFuzzy)?.let { return it }
                }
            }
            pos++
        }
        return null
    }

    private fun tryReadCode128From(
        runs: IntArray,
        runCount: Int,
        startPos: Int,
        startCode: Int,
        allowFuzzy: Boolean
    ): String? {
        var refSum = 0
        for (i in 0 until 6) refSum += runs[startPos + i]
        val expectedUnit = refSum / 11f
        val minUnit = if (allowFuzzy) 0.55f else 0.65f
        if (expectedUnit < minUnit) return null

        val minRatio = if (allowFuzzy) 7.1f else 7.8f
        val maxRatio = if (allowFuzzy) 15.8f else 14.5f

        val codes = ArrayList<Int>(24)
        codes.add(startCode)
        var idx = startPos + 6
        var sawStop = false

        while (idx + 6 <= runCount) {
            if (idx + 7 <= runCount) {
                var stopSum = 0
                for (i in 0 until 7) stopSum += runs[idx + i]
                val stopRatio = stopSum / expectedUnit
                if (stopRatio in 9.5f..17.5f) {
                    val stopPat = quantizeGroup(runs, idx, 7, 13)
                    if (stopPat == "2331112") {
                        sawStop = true
                        break
                    } else if (allowFuzzy) {
                        val scale = 13f / stopSum.toFloat()
                        var err = 0f
                        for (i in 0 until 7) err += abs(runs[idx + i] * scale - STOP_TARGET[i])
                        if (err < 1.65f) {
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
        return if (text.isNotEmpty() && text.all { it.code in 32..126 }) text else null
    }

    private fun decodeEan13(runs: IntArray, runCount: Int): String? {
        val need = 59
        if (runCount < need) return null
        val maxStart = runCount - need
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

    private fun decodeCode39(runs: IntArray, runCount: Int): String? {
        val minRuns = 29
        if (runCount < minRuns) return null
        var pos = 0
        while (pos <= runCount - minRuns) {
            if ((pos and 1) == 0 && matchCode39Char(runs, pos) == '*') {
                readCode39From(runs, runCount, pos)?.let { return it }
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

    private fun readCode39From(runs: IntArray, runCount: Int, startPos: Int): String? {
        val sb = StringBuilder()
        var idx = startPos + 10
        while (idx + 9 <= runCount) {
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
