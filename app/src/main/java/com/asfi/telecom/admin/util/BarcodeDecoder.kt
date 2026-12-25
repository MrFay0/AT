package com.asfi.telecom.admin.util

import kotlin.math.abs

/**
 * Zero-dependency pure-Kotlin 1D barcode decoder compatible with Android 4.1.2 (API 16).
 * Operates directly on NV21 camera preview luminance (Y) bytes without external SDKs.
 * Supports:
 * - Code 128 (Sets A, B, C with mod-103 checksum) — matches Asfi Telecom AT-XXXXXX stickers
 * - EAN-13 (with mod-10 checksum) — matches retail product boxes
 * - Code 39 (with * start/stop guards) — matches warehouse labels
 */
object BarcodeDecoder {

    private val CODE128_MAP: Map<String, Int> by lazy {
        val m = HashMap<String, Int>(120)
        for (i in 0..105) {
            m[BarcodeCipher.CODE128_PATTERNS[i]] = i
        }
        m
    }

    // EAN-13 L/G/R encodings (7 modules each)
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

    // Code 39 narrow/wide patterns (9 elements: B S B S B S B S B, '0'=narrow, '1'=wide)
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
     * Scans multiple horizontal and vertical luminance lines across the central viewfinder band
     * of an NV21 camera frame so both portrait and landscape barcodes decode reliably.
     */
    fun decodeNv21(data: ByteArray, width: Int, height: Int): String? {
        if (width < 80 || height < 80 || data.size < width * height) return null

        // Pre-allocate line buffers to keep GC quiet on Android 4.1.2
        val hLine = IntArray(width)
        val vLine = IntArray(height)

        // 1. Scan vertical columns first (most common when holding phone portrait with a horizontal barcode)
        val colOffsets = intArrayOf(0, -10, 10, -20, 20, -32, 32, -46, 46)
        val midX = width / 2
        for (dx in colOffsets) {
            val x = midX + (dx * width / 200)
            if (x in 1 until width - 1) {
                for (y in 0 until height) {
                    // Slight 3px cross-line average reduces sensor grain on cheap legacy cameras
                    val rowStart = y * width
                    val l = (data[rowStart + x - 1].toInt() and 0xFF) +
                        (data[rowStart + x].toInt() and 0xFF) * 2 +
                        (data[rowStart + x + 1].toInt() and 0xFF)
                    vLine[y] = l shr 2
                }
                val hit = decodeGrayLine(vLine, height)
                if (hit != null) return hit
            }
        }

        // 2. Scan horizontal rows (landscape stickers, tablets, or rotated labels)
        val rowOffsets = intArrayOf(0, -10, 10, -22, 22, -36, 36)
        val midY = height / 2
        for (dy in rowOffsets) {
            val y = midY + (dy * height / 200)
            if (y in 1 until height - 1) {
                val rPrev = (y - 1) * width
                val rCur = y * width
                val rNext = (y + 1) * width
                for (x in 0 until width) {
                    val l = (data[rPrev + x].toInt() and 0xFF) +
                        (data[rCur + x].toInt() and 0xFF) * 2 +
                        (data[rNext + x].toInt() and 0xFF)
                    hLine[x] = l shr 2
                }
                val hit = decodeGrayLine(hLine, width)
                if (hit != null) return hit
            }
        }
        return null
    }

    internal fun decodeGrayLine(lum: IntArray, len: Int): String? {
        if (len < 60) return null
        val runs = extractRunsAdaptive(lum, len) ?: return null
        if (runs.size < 20) return null

        // Try forward first, then reversed (upside down), keeping index 0 on a dark bar
        decodeFromRuns(runs)?.let { return it }

        val dropFirst = if ((runs.size and 1) == 0) 1 else 0
        val revLen = runs.size - dropFirst
        if (revLen < 20) return null
        val rev = IntArray(revLen)
        for (i in 0 until revLen) rev[i] = runs[runs.size - 1 - dropFirst - i]
        return decodeFromRuns(rev)
    }

    private fun decodeFromRuns(runs: IntArray): String? {
        decodeCode128(runs)?.let { return it }
        decodeEan13(runs)?.let { return it }
        decodeCode39(runs)?.let { return it }
        return null
    }

    /**
     * Converts a 1D luminance array into alternating run lengths starting with a DARK bar.
     * Uses a sliding window adaptive threshold so shadows and glossy sticker glare stay clean.
     */
    private fun extractRunsAdaptive(lum: IntArray, len: Int): IntArray? {
        // Compute global contrast guard to skip blank walls quickly
        var gMin = 255
        var gMax = 0
        var i = 0
        while (i < len) {
            val v = lum[i]
            if (v < gMin) gMin = v
            if (v > gMax) gMax = v
            i += 2
        }
        if (gMax - gMin < 38) return null

        // Sliding window prefix sum for local threshold
        val prefix = IntArray(len + 1)
        for (idx in 0 until len) prefix[idx + 1] = prefix[idx] + lum[idx]
        val halfWin = (len / 14).coerceIn(16, 48)
        val minContrast = ((gMax - gMin) * 0.14f).toInt().coerceAtLeast(8)

        val out = IntArray(len)
        var runCount = 0
        var started = false
        var currentIsBar = false
        var curLen = 0
        var prevAvg = (gMin + gMax) / 2

        for (idx in 0 until len) {
            val lo = (idx - halfWin).coerceAtLeast(0)
            val hi = (idx + halfWin + 1).coerceAtMost(len)
            val localMean = (prefix[hi] - prefix[lo]) / (hi - lo)
            val v = lum[idx]
            val isBar = when {
                v < localMean - 6 -> true
                v > localMean + 6 -> false
                else -> if (started) currentIsBar else (v < prevAvg)
            }
            prevAvg = localMean

            if (!started) {
                if (isBar) {
                    // Only start once we've moved past an initial quiet white region
                    if (idx > 2) {
                        started = true
                        currentIsBar = true
                        curLen = 1
                    }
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
        if (started && curLen > 0 && runCount < out.size) {
            out[runCount++] = curLen
        }
        if (runCount < 18 || minContrast < 0) return null
        return out.copyOf(runCount)
    }

    /**
     * Normalized width quantization for a group of `count` runs totaling `totalModules`.
     */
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
        if (acc != totalModules) return null
        return sb.toString()
    }

    private fun decodeCode128(runs: IntArray): String? {
        // Start A = 103, Start B = 104, Start C = 105; Stop = 106 (7 runs, 13 modules)
        // Each data symbol = 6 runs, 11 modules
        val maxStart = runs.size - 25
        var pos = 0
        while (pos <= maxStart) {
            // Start symbol must begin on an even index (a BAR)
            if ((pos and 1) == 0) {
                val pat = quantizeGroup(runs, pos, 6, 11)
                val startCode = if (pat != null) CODE128_MAP[pat] else null
                if (startCode == 103 || startCode == 104 || startCode == 105) {
                    val result = tryReadCode128From(runs, pos, startCode)
                    if (result != null) return result
                }
            }
            pos++
        }
        return null
    }

    private fun tryReadCode128From(runs: IntArray, startPos: Int, startCode: Int): String? {
        // Quick bar-unit reference from start symbol
        var refSum = 0
        for (i in 0 until 6) refSum += runs[startPos + i]
        val expectedUnit = refSum / 11f
        if (expectedUnit < 0.7f) return null

        val codes = ArrayList<Int>(24)
        codes.add(startCode)
        var idx = startPos + 6
        var sawStop = false

        while (idx + 6 <= runs.size) {
            // Check for stop pattern (7 runs, 13 modules: "2331112")
            if (idx + 7 <= runs.size) {
                var stopSum = 0
                for (i in 0 until 7) stopSum += runs[idx + i]
                val stopRatio = stopSum / expectedUnit
                if (stopRatio in 10.5f..15.8f) {
                    val stopPat = quantizeGroup(runs, idx, 7, 13)
                    if (stopPat == "2331112") {
                        sawStop = true
                        break
                    }
                }
            }

            // Read next 6-run symbol
            var symSum = 0
            for (i in 0 until 6) symSum += runs[idx + i]
            val ratio = symSum / expectedUnit
            if (ratio < 8.4f || ratio > 13.8f) return null

            val pat = quantizeGroup(runs, idx, 6, 11) ?: return null
            val v = CODE128_MAP[pat] ?: return null
            codes.add(v)
            idx += 6
            if (codes.size > 48) return null
        }

        if (!sawStop || codes.size < 3) return null // start + >=1 data + checksum

        val checkVal = codes[codes.size - 1]
        var sum = codes[0]
        for (i in 1 until codes.size - 1) {
            sum += codes[i] * i
        }
        if (sum % 103 != checkVal) return null

        // Decode symbols into text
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
                    c in 64..95 -> {} // control chars skipped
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
        // Total EAN-13 = 3 (start) + 24 (left 6) + 5 (center) + 24 (right 6) + 3 (end) = 59 runs
        val need = 59
        if (runs.size < need) return null
        val maxStart = runs.size - need
        var pos = 0
        while (pos <= maxStart) {
            if ((pos and 1) == 0) {
                val res = tryReadEan13From(runs, pos)
                if (res != null) return res
            }
            pos++
        }
        return null
    }

    private fun tryReadEan13From(runs: IntArray, startPos: Int): String? {
        // Start guard: 1-1-1
        val s0 = runs[startPos]
        val s1 = runs[startPos + 1]
        val s2 = runs[startPos + 2]
        val guardAvg = (s0 + s1 + s2) / 3f
        if (guardAvg < 0.7f) return null
        if (abs(s0 - guardAvg) > guardAvg * 0.65f ||
            abs(s1 - guardAvg) > guardAvg * 0.65f ||
            abs(s2 - guardAvg) > guardAvg * 0.65f
        ) return null

        // Middle guard at startPos + 27: 1-1-1-1-1
        var midSum = 0
        for (i in 0 until 5) midSum += runs[startPos + 27 + i]
        val midAvg = midSum / 5f
        if (midAvg < guardAvg * 0.55f || midAvg > guardAvg * 1.65f) return null

        // End guard at startPos + 56: 1-1-1
        val endSum = runs[startPos + 56] + runs[startPos + 57] + runs[startPos + 58]
        val endAvg = endSum / 3f
        if (endAvg < guardAvg * 0.55f || endAvg > guardAvg * 1.65f) return null

        val paritySb = StringBuilder(6)
        val digits = IntArray(13)

        // Left 6 digits (S-B-S-B? Wait: after B-S-B start guard, runs start with SPACE)
        for (d in 0 until 6) {
            val offset = startPos + 3 + d * 4
            val pat = quantizeGroup(runs, offset, 4, 7) ?: return null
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

        // Right 6 digits
        for (d in 0 until 6) {
            val offset = startPos + 32 + d * 4
            val pat = quantizeGroup(runs, offset, 4, 7) ?: return null
            val idxR = EAN_R.indexOf(pat)
            if (idxR < 0) return null
            digits[d + 7] = idxR
        }

        // Verify EAN-13 mod-10 checksum
        var sum = 0
        for (i in 0 until 12) {
            sum += digits[i] * if (i % 2 == 0) 1 else 3
        }
        val expectedCheck = (10 - (sum % 10)) % 10
        if (digits[12] != expectedCheck) return null

        val out = StringBuilder(13)
        for (d in digits) out.append(d)
        return out.toString()
    }

    private fun decodeCode39(runs: IntArray): String? {
        // Each character = 9 elements + 1 inter-character space (10 runs)
        val minRuns = 29 // '*' + 1 char + '*'
        if (runs.size < minRuns) return null

        var pos = 0
        while (pos <= runs.size - minRuns) {
            if ((pos and 1) == 0) {
                val firstChar = matchCode39Char(runs, pos)
                if (firstChar == '*') {
                    val res = readCode39From(runs, pos)
                    if (res != null) return res
                }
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
        if (maxW < minW * 1.45f) return null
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
        if (wideCount != 3) return null
        return CODE39_PATTERNS[sb.toString()]
    }

    private fun readCode39From(runs: IntArray, startPos: Int): String? {
        val sb = StringBuilder()
        var idx = startPos + 10 // skip '*' + gap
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
