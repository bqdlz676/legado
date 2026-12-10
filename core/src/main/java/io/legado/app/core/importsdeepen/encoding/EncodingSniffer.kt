package io.legado.app.core.importsdeepen.encoding

/**
 * 编码嗅探结论：首项 + 全量候选（按置信度降序）+ 留痕。
 *
 * 为什么首项可空：证据不足时首项仍是 UNKNOWN，[primary] 置空让上层明确走「人工选择」分支，
 * 而不是拿一个低置信度结论当定论。
 */
data class EncodingResult(
    val primary: EncodingCandidate?,
    val candidates: List<EncodingCandidate>,
    val notes: List<EncodingNote>,
)

/**
 * 编码嗅探器：BOM 判定 + UTF-8 严格校验 + GB18030 启发式打分 + UTF-16 零字节模式。
 *
 * 口径：
 * 1. 只吃头部字节数组，不打开文件、不抛异常；null / 空数组落空输入分支；
 * 2. 判定顺序固定：BOM > 严格 UTF-8 > GB18030 双字节命中 > UTF-16 零字节；
 * 3. 候选按置信度降序，同置信度按枚举固定序，同输入两次调用结果逐位一致；
 * 4. 各路证据都弱时列出 UNKNOWN 低置信度候选，不硬猜、不抛异常。
 */
object EncodingSniffer {

    /** 短样本下限（字节）：低于此值命中比例不稳，置信度封顶并记 [EncodingNote.SHORT_SAMPLE]。 */
    private const val SHORT_SAMPLE_BYTES = 32

    /** GB18030 双字节命中比例达到此值才出 GB 候选；低于视为偶然噪声。 */
    private const val GB_MIN_RATIO = 0.15

    /** UTF-16 无 BOM 零字节占比阈值：奇偶位零字节达此值才出 UTF-16 候选。 */
    private const val UTF16_ZERO_RATIO = 0.30

    /** 首项采信阈值：置信度低于此值 [EncodingResult.primary] 置空，交上层人工复核。 */
    private const val PRIMARY_THRESHOLD = 0.50

    /**
     * 嗅探头部字节。
     *
     * @param head 文件头部字节（可取前 N 字节）；null / 空数组走空输入分支，不抛异常。
     */
    fun sniff(head: ByteArray?): EncodingResult {
        if (head == null || head.isEmpty()) {
            val unknown = EncodingCandidate(EncodingKind.UNKNOWN, 0.0, "输入为空，无字节可判")
            return EncodingResult(null, listOf(unknown), listOf(EncodingNote.EMPTY_INPUT))
        }

        val n = head.size
        val notes = mutableListOf<EncodingNote>()
        val candidates = mutableListOf<EncodingCandidate>()

        // 第一路：BOM 定死，命中即高置信度结论；BOM 字节不会说谎。
        bomCandidate(head)?.let {
            candidates += it
            notes += it.bomNote()
            // BOM 命中同样走短样本封顶：样本 <32 字节时置信度压到 0.50，与其余候选同一口径对账。
            return finish(candidates, notes, n, capShort = true)
        }

        // 第二路：UTF-8 逐字节严格校验；通过才出 UTF-8 候选。
        if (validateUtf8(head)) {
            val ascii = head.all { (it.toInt() and 0xFF) <= 0x7F }
            val confidence = if (ascii) 0.92 else 0.85
            candidates += EncodingCandidate(
                kind = EncodingKind.UTF8,
                confidence = confidence,
                evidence = if (ascii) "纯 ASCII 字节，按 UTF-8 解码无歧义" else "通过 UTF-8 逐字节严格校验",
            )
            notes += EncodingNote.STRICT_UTF8
        }

        // 第三路：GB18030 双字节区间命中打分；只统计区间命中，不做严格解码。
        val gbRatio = gbDoubleByteRatio(head)
        if (gbRatio >= GB_MIN_RATIO) {
            val confidence = (0.35 + 0.45 * gbRatio).coerceAtMost(0.80)
            candidates += EncodingCandidate(
                kind = EncodingKind.GB18030,
                confidence = confidence,
                evidence = "双字节区间命中比例 ${"%.2f".format(gbRatio)}",
            )
            notes += EncodingNote.GB_DOUBLE_BYTE
        }

        // 第四路：无 BOM UTF-16 零字节奇偶位模式；零字节偏落一端才出候选。
        utf16ZeroCandidate(head)?.let {
            candidates += it
            notes += EncodingNote.UTF16_ZERO_BYTE
        }

        if (n < SHORT_SAMPLE_BYTES) notes += EncodingNote.SHORT_SAMPLE

        if (candidates.isEmpty()) {
            candidates += EncodingCandidate(EncodingKind.UNKNOWN, 0.10, "各路证据均不足，无法判定")
            notes += EncodingNote.UNCERTAIN
        }
        return finish(candidates, notes, n)
    }

    /** BOM 三路：UTF-8 / UTF-16LE / UTF-16BE；越界先判长度，短头不崩溃。 */
    private fun bomCandidate(head: ByteArray): EncodingCandidate? {
        val n = head.size
        if (n >= 3 && head[0] == 0xEF.toByte() && head[1] == 0xBB.toByte() && head[2] == 0xBF.toByte()) {
            return EncodingCandidate(EncodingKind.UTF8, 1.0, "命中 EF BB BF UTF-8 BOM")
        }
        if (n >= 2 && head[0] == 0xFF.toByte() && head[1] == 0xFE.toByte()) {
            return EncodingCandidate(EncodingKind.UTF16LE, 1.0, "命中 FF FE UTF-16 小端 BOM")
        }
        if (n >= 2 && head[0] == 0xFE.toByte() && head[1] == 0xFF.toByte()) {
            return EncodingCandidate(EncodingKind.UTF16BE, 1.0, "命中 FE FF UTF-16 大端 BOM")
        }
        return null
    }

    private fun EncodingCandidate.bomNote(): EncodingNote = when (kind) {
        EncodingKind.UTF8 -> EncodingNote.BOM_UTF8
        EncodingKind.UTF16LE -> EncodingNote.BOM_UTF16_LE
        EncodingKind.UTF16BE -> EncodingNote.BOM_UTF16_BE
        else -> EncodingNote.UNCERTAIN
    }

    /** 续字节判定：0x80..0xBF 才是合法 trailing byte；其余一律非法。 */
    private fun isTrail(b: Int): Boolean = b in 0x80..0xBF

    /**
     * UTF-8 严格校验：拒绝过长编码、代理区码点、超范围码点、游离续字节；
     * 末尾停在多字节字符中间判非法（短截断样本交上层，不在此硬解）。
     */
    private fun validateUtf8(bytes: ByteArray): Boolean {
        var i = 0
        val n = bytes.size
        while (i < n) {
            val b = bytes[i].toInt() and 0xFF
            when {
                b <= 0x7F -> i += 1
                b in 0xC2..0xDF -> {
                    if (i + 1 >= n || !isTrail(bytes[i + 1].toInt() and 0xFF)) return false
                    i += 2
                }
                b in 0xE0..0xEF -> {
                    if (i + 2 >= n) return false
                    val t1 = bytes[i + 1].toInt() and 0xFF
                    val t2 = bytes[i + 2].toInt() and 0xFF
                    if (b == 0xE0 && t1 < 0xA0) return false // E0 起头低位过浅
                    if (b == 0xED && t1 > 0x9F) return false // 代理区码点
                    if (!isTrail(t1) || !isTrail(t2)) return false
                    i += 3
                }
                b in 0xF0..0xF4 -> {
                    if (i + 3 >= n) return false
                    val t1 = bytes[i + 1].toInt() and 0xFF
                    val t2 = bytes[i + 2].toInt() and 0xFF
                    val t3 = bytes[i + 3].toInt() and 0xFF
                    if (b == 0xF0 && t1 < 0xA0) return false
                    if (b == 0xF4 && t1 > 0x8F) return false
                    if (!isTrail(t1) || !isTrail(t2) || !isTrail(t3)) return false
                    i += 4
                }
                else -> return false // 0xC0/0xC1 过长、0x80..0xBF 游离、0xF5+ 超范围
            }
        }
        return true
    }

    /** GB18030 双字节命中比例：首字节 0x81..0xFE，次字节 0x40..0x7E 或 0x80..0xFE。 */
    private fun gbDoubleByteRatio(bytes: ByteArray): Double {
        val n = bytes.size
        if (n < 2) return 0.0
        var hits = 0
        var pairs = 0
        var i = 0
        while (i + 1 < n) {
            val lead = bytes[i].toInt() and 0xFF
            val trail = bytes[i + 1].toInt() and 0xFF
            if (lead in 0x81..0xFE && (trail in 0x40..0x7E || trail in 0x80..0xFE)) hits += 1
            pairs += 1
            i += 1
        }
        return hits.toDouble() / pairs
    }

    /** 无 BOM UTF-16：零字节偏落偶位为大端、偏落奇位为小端；占比不足不出候选。 */
    private fun utf16ZeroCandidate(bytes: ByteArray): EncodingCandidate? {
        val n = bytes.size
        if (n == 0) return null
        var even = 0
        var odd = 0
        for (i in bytes.indices) {
            if ((bytes[i].toInt() and 0xFF) == 0) {
                if (i % 2 == 0) even += 1 else odd += 1
            }
        }
        val zero = even + odd
        if (zero.toDouble() / n < UTF16_ZERO_RATIO) return null
        return if (even >= odd) {
            EncodingCandidate(EncodingKind.UTF16BE, 0.55, "零字节偏落偶位（大端特征）")
        } else {
            EncodingCandidate(EncodingKind.UTF16LE, 0.55, "零字节偏落奇位（小端特征）")
        }
    }

    /** 收尾：短样本封顶置信度（BOM 铁证除外）；候选降序稳定排列；首项低于采信阈值置空。 */
    private fun finish(
        candidates: List<EncodingCandidate>,
        notes: List<EncodingNote>,
        sampleBytes: Int,
        capShort: Boolean = true,
    ): EncodingResult {
        val capped = if (capShort && sampleBytes < SHORT_SAMPLE_BYTES) {
            candidates.map { it.copy(confidence = it.confidence.coerceAtMost(0.50)) }
        } else {
            candidates
        }
        val ordered = capped.sortedWith(
            compareByDescending<EncodingCandidate> { it.confidence }.thenBy { it.kind.ordinal },
        )
        val top = ordered.first()
        val primary = if (top.kind != EncodingKind.UNKNOWN && top.confidence >= PRIMARY_THRESHOLD) top else null
        return EncodingResult(primary, ordered, notes.toList())
    }
}
