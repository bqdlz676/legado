package io.legado.app.ui.txt

/**
 * [TxtEncodingState] 纯函数判定器：吃头部前缀字节，出编码裁决 + 正文起始偏移；
 * 不打开文件、不读 Prefs、不联网、不抛异常，任何残缺输入都落封闭分支。
 *
 * 〔判定顺序固定〕BOM > 严格 UTF-8 > GB18030 区间命中 > 无 BOM UTF-16 零字节模式 >
 * 兜底；并列时按此序确定，同输入两次调用结果一致。字节一律先 `toInt() and 0xFF`
 * 转无符号整数再比较，禁止 Byte 与 Int 直接混比。
 *
 * 〔输入口径〕调用方给头部前缀（建议前若干 KB），本件不截断输入、不补读尾部；末尾
 * 停在多字节字符中间记截断，不判非法。文件读取与正文回写归接线层。
 */
object TxtEncodingDetector {

    /**
     * 探测入口：吃前缀字节，出封闭判定结论。
     *
     * @param prefix 文件头部字节；空数组落 [TxtEncodingState.TxtEncodingRejected] 的
     *   [TxtEncodingRejectReason.EMPTY_INPUT]，不抛异常、不兜底默认编码
     */
    fun detect(prefix: ByteArray): TxtEncodingState {
        if (prefix.isEmpty()) {
            return TxtEncodingState.TxtEncodingRejected(
                reason = TxtEncodingRejectReason.EMPTY_INPUT,
                message = "prefix byte array is empty",
                bodyOffset = 0,
                evidence = null,
            )
        }

        val end = prefix.size
        val bom = detectBom(prefix)
        if (bom != null) {
            val bodyStart = bom.bytesConsumed
            if (bodyStart >= end) {
                return TxtEncodingState.TxtEncodingRejected(
                    reason = TxtEncodingRejectReason.BOM_ONLY,
                    message = "BOM bytes only, no body follows",
                    bodyOffset = bodyStart,
                    evidence = bom.evidence,
                )
            }
            if (bom.evidence == TxtEncodingEvidence.BOM_UTF8) {
                val scan = scanUtf8(prefix, bodyStart, end)
                if (!scan.valid) {
                    return TxtEncodingState.TxtEncodingRejected(
                        reason = TxtEncodingRejectReason.BOM_CONTRADICTION,
                        message = "UTF-8 BOM followed by body that fails strict UTF-8 scan",
                        bodyOffset = bodyStart,
                        evidence = bom.evidence,
                    )
                }
            }
            return TxtEncodingState.TxtEncodingResolved(
                charset = bom.charset,
                bodyOffset = bodyStart,
                evidence = bom.evidence,
                note = "BOM hit at head",
            )
        }

        if (end < TxtEncodingLimits.SHORT_PREFIX_BYTES) {
            val allAscii = (0 until end).all { index ->
                (prefix[index].toInt() and 0xFF) <= 0x7F
            }
            if (allAscii) {
                return TxtEncodingState.TxtEncodingFallback(
                    charset = TxtEncodingLimits.CHARSET_UTF8,
                    bodyOffset = 0,
                    evidence = TxtEncodingEvidence.FALLBACK_UTF8,
                    note = "short ASCII prefix, fallback UTF-8 pending longer head",
                )
            }
            // 短前缀里停在多字节字符中间属截断，不计非法：UTF-8 扫描零非法即按 UTF-8 落定，
            // 仅含非法续字节 / 非法引导字节才落短前缀拒绝。
            val shortScan = scanUtf8(prefix, 0, end)
            if (shortScan.invalidCount == 0) {
                return TxtEncodingState.TxtEncodingResolved(
                    charset = TxtEncodingLimits.CHARSET_UTF8,
                    bodyOffset = 0,
                    evidence = TxtEncodingEvidence.STRICT_UTF8,
                    note = "short prefix truncated at multibyte tail, strict UTF-8 scan otherwise clean",
                )
            }
            return TxtEncodingState.TxtEncodingRejected(
                reason = TxtEncodingRejectReason.SHORT_PREFIX,
                message = "prefix shorter than three bytes and contains non-ASCII byte",
                bodyOffset = 0,
                evidence = null,
            )
        }

        val utf8 = scanUtf8(prefix, 0, end)
        if (utf8.valid) {
            return TxtEncodingState.TxtEncodingResolved(
                charset = TxtEncodingLimits.CHARSET_UTF8,
                bodyOffset = 0,
                evidence = TxtEncodingEvidence.STRICT_UTF8,
                note = "strict UTF-8 scan passed",
            )
        }

        val gbHits = countGb18030Pairs(prefix, 0, end)
        if (gbHits > 0) {
            return TxtEncodingState.TxtEncodingResolved(
                charset = TxtEncodingLimits.CHARSET_GB18030,
                bodyOffset = 0,
                evidence = TxtEncodingEvidence.GB18030_RANGE_HIT,
                note = "GB18030 range pair hit",
            )
        }

        val utf16 = detectUtf16Pattern(prefix, 0, end)
        if (utf16 != null) {
            return TxtEncodingState.TxtEncodingResolved(
                charset = utf16.first,
                bodyOffset = 0,
                evidence = TxtEncodingEvidence.UTF16_ZERO_PATTERN,
                note = "UTF-16 zero byte parity pattern",
            )
        }

        return TxtEncodingState.TxtEncodingFallback(
            charset = TxtEncodingLimits.CHARSET_GB18030,
            bodyOffset = 0,
            evidence = TxtEncodingEvidence.FALLBACK_GB18030,
            note = "invalid UTF-8 with no alternative candidate, fallback GB18030",
        )
    }

    /** BOM 识别命中：依据码、编码名与已消费字节数；未命中返回 `null`。 */
    private data class BomHit(
        val evidence: TxtEncodingEvidence,
        val charset: String,
        val bytesConsumed: Int,
    )

    private fun detectBom(bytes: ByteArray): BomHit? {
        if (bytes.size >= 3) {
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            val b2 = bytes[2].toInt() and 0xFF
            if (b0 == 0xEF && b1 == 0xBB && b2 == 0xBF) {
                return BomHit(TxtEncodingEvidence.BOM_UTF8, TxtEncodingLimits.CHARSET_UTF8, 3)
            }
        }
        if (bytes.size >= 2) {
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            if (b0 == 0xFF && b1 == 0xFE) {
                return BomHit(TxtEncodingEvidence.BOM_UTF16_LE, TxtEncodingLimits.CHARSET_UTF16_LE, 2)
            }
            if (b0 == 0xFE && b1 == 0xFF) {
                return BomHit(TxtEncodingEvidence.BOM_UTF16_BE, TxtEncodingLimits.CHARSET_UTF16_BE, 2)
            }
        }
        return null
    }

    /** UTF-8 严格扫描结果：是否整体合法、末尾是否截断、非法字节数。 */
    private data class Utf8Scan(
        val valid: Boolean,
        val truncated: Boolean,
        val invalidCount: Int,
    )

    private fun scanUtf8(bytes: ByteArray, start: Int, end: Int): Utf8Scan {
        var i = start
        var invalid = 0
        var truncated = false
        val n = minOf(bytes.size, end)
        while (i < n) {
            val b = bytes[i].toInt() and 0xFF
            when {
                b <= 0x7F -> i++
                b in 0xC2..0xDF -> {
                    if (i + 1 >= n) {
                        truncated = true
                        break
                    }
                    val c1 = bytes[i + 1].toInt() and 0xFF
                    if (c1 in 0x80..0xBF) i += 2 else {
                        invalid++
                        i++
                    }
                }
                b in 0xE0..0xEF -> {
                    if (i + 2 >= n) {
                        truncated = true
                        break
                    }
                    val c1 = bytes[i + 1].toInt() and 0xFF
                    val c2 = bytes[i + 2].toInt() and 0xFF
                    val tailOk = c1 in 0x80..0xBF && c2 in 0x80..0xBF && when (b) {
                        0xE0 -> c1 >= 0xA0
                        0xED -> c1 <= 0x9F
                        else -> true
                    }
                    if (tailOk) i += 3 else {
                        invalid++
                        i++
                    }
                }
                b in 0xF0..0xF4 -> {
                    if (i + 3 >= n) {
                        truncated = true
                        break
                    }
                    val c1 = bytes[i + 1].toInt() and 0xFF
                    val c2 = bytes[i + 2].toInt() and 0xFF
                    val c3 = bytes[i + 3].toInt() and 0xFF
                    val tailOk = c1 in 0x80..0xBF && c2 in 0x80..0xBF && c3 in 0x80..0xBF &&
                        when (b) {
                            0xF0 -> c1 >= 0x90
                            0xF4 -> c1 <= 0x8F
                            else -> true
                        }
                    if (tailOk) i += 4 else {
                        invalid++
                        i++
                    }
                }
                else -> {
                    invalid++
                    i++
                }
            }
        }
        return Utf8Scan(valid = invalid == 0, truncated = truncated, invalidCount = invalid)
    }

    /**
     * 扫 GB18030 / GBK 双字节与四字节区间命中；返回命中组数。区间口径同
     * `core/charset/CharsetDetector` 的 `scanDoubleByte`：首字节 0x81..0xFE，
     * 双字节尾字节 0x40..0x7E / 0x80..0xFE，四字节 0x30..0x39 / 0x81..0xFE / 0x30..0x39。
     */
    private fun countGb18030Pairs(bytes: ByteArray, start: Int, end: Int): Int {
        var pairs = 0
        var i = start
        val n = minOf(bytes.size, end)
        while (i < n) {
            val b = bytes[i].toInt() and 0xFF
            if (b in 0x81..0xFE) {
                if (i + 3 < n) {
                    val b2 = bytes[i + 1].toInt() and 0xFF
                    val b3 = bytes[i + 2].toInt() and 0xFF
                    val b4 = bytes[i + 3].toInt() and 0xFF
                    if (b2 in 0x30..0x39 && b3 in 0x81..0xFE && b4 in 0x30..0x39) {
                        pairs++
                        i += 4
                        continue
                    }
                }
                if (i + 1 < n) {
                    val trail = bytes[i + 1].toInt() and 0xFF
                    if (trail in 0x40..0x7E || trail in 0x80..0xFE) {
                        pairs++
                        i += 2
                        continue
                    }
                }
            }
            i++
        }
        return pairs
    }

    /**
     * 无 BOM UTF-16 零字节模式：按零字节落奇偶位判 LE / BE；样本不足或占比不够返回
     * `null`，不出候选。并列时小端先判，固定确定序，两次调用结果一致。
     */
    private fun detectUtf16Pattern(
        bytes: ByteArray,
        start: Int,
        end: Int,
    ): Pair<String, TxtEncodingEvidence>? {
        val n = minOf(bytes.size, end)
        val length = n - start
        if (length < 4) return null
        var zeroEven = 0
        var zeroOdd = 0
        for (i in start until n) {
            if ((bytes[i].toInt() and 0xFF) == 0) {
                if ((i - start) % 2 == 0) zeroEven++ else zeroOdd++
            }
        }
        val oddRatio = zeroOdd.toFloat() / length
        val evenRatio = zeroEven.toFloat() / length
        return when {
            oddRatio >= TxtEncodingLimits.UTF16_ZERO_RATIO ->
                TxtEncodingLimits.CHARSET_UTF16_LE to TxtEncodingEvidence.UTF16_ZERO_PATTERN
            evenRatio >= TxtEncodingLimits.UTF16_ZERO_RATIO ->
                TxtEncodingLimits.CHARSET_UTF16_BE to TxtEncodingEvidence.UTF16_ZERO_PATTERN
            else -> null
        }
    }
}
