package io.legado.app.core.host.dousplit

/**
 * 长句再切分宿主：优先在停顿标点处断开，标点稀疏时按字数硬切。
 * 为什么优先标点：朗读断在逗号处听感自然，硬切会切断词义（"不/可/以"被拆开就听不出原意）。
 * 适用条件：单句输入，不做跨句合并。
 */
class DousplitHost {

    /**
     * 切分入口：先拦上限非正与超量程、空句，再在每个字数窗口内从后往前找停顿标点，找不到才硬切。
     * 停顿优先于字数，保证断句落在自然语气处；片段偏移相对原句连续覆盖，不留空也不重叠。
     */
    fun split(input: DousplitInput): DousplitResult {
        if (input.limit <= 0) {
            return DousplitResult.Failed(CODE_BAD_LIMIT, KEY_BAD_LIMIT)
        }
        val text = input.sentence
        if (text.isEmpty()) {
            return DousplitResult.Empty(KEY_EMPTY)
        }
        if (input.limit > MAX_LIMIT) {
            return DousplitResult.Failed(CODE_LIMIT_TOO_BIG, KEY_LIMIT_TOO_BIG)
        }
        val segments = mutableListOf<DousplitSegment>()
        var start = 0
        var commas = 0
        while (start < text.length) {
            val hardEnd = if (start + input.limit > text.length) text.length else start + input.limit
            if (hardEnd == text.length) {
                val tail = text.substring(start).trim()
                if (tail.isNotEmpty()) segments.add(DousplitSegment(start, text.length, tail))
                break
            }
            // 在窗口内从后往前找停顿，找不到才硬切。
            var cut = -1
            var k = hardEnd - 1
            while (k > start) {
                if (DousplitPauses.isPause(text[k])) {
                    cut = k + 1
                    commas += 1
                    break
                }
                k -= 1
            }
            if (cut <= start) cut = hardEnd
            val piece = text.substring(start, cut).trim()
            if (piece.isNotEmpty()) segments.add(DousplitSegment(start, cut, piece))
            start = cut
        }
        if (segments.isEmpty()) {
            return DousplitResult.Empty(KEY_NO_SEGMENT)
        }
        // 整句落在单一窗口内无需硬切：单段且无停顿也记 Ready；多段且无停顿才是硬切降级。
        if (commas == 0 && segments.size > 1) {
            return DousplitResult.Degraded(segments, KEY_HARD_CUT)
        }
        var longest = 0
        for (i in segments.indices) {
            val len = segments[i].end - segments[i].start
            val best = segments[longest].end - segments[longest].start
            if (len > best) longest = i
        }
        return DousplitResult.Ready(segments, longest, commas)
    }

    /** 段数，供统计；非法结果给 0。 */
    fun count(result: DousplitResult): Int = when (result) {
        is DousplitResult.Ready -> result.segments.size
        is DousplitResult.Degraded -> result.segments.size
        else -> 0
    }

    /** 末段过短（不足 minLen）时并入前一段，避免朗读出现两字一句的碎句。 */
    fun rebalance(segments: List<DousplitSegment>, minLen: Int): List<DousplitSegment> {
        if (segments.size < 2 || minLen <= 0) return segments
        val last = segments[segments.size - 1]
        if (last.end - last.start >= minLen) return segments
        val prev = segments[segments.size - 2]
        val merged = DousplitSegment(prev.start, last.end, prev.text + last.text)
        val out = mutableListOf<DousplitSegment>()
        for (i in 0 until segments.size - 2) out.add(segments[i])
        out.add(merged)
        return out
    }

    /** 平均段长，用于调参；无段给 0。 */
    fun avgLength(segments: List<DousplitSegment>): Int {
        if (segments.isEmpty()) return 0
        var sum = 0
        for (s in segments) sum += s.end - s.start
        return sum / segments.size
    }

    companion object {
        const val MAX_LIMIT = 200
        const val CODE_BAD_LIMIT = 1
        const val CODE_LIMIT_TOO_BIG = 2
        const val KEY_BAD_LIMIT = "dou.split.bad_limit"
        const val KEY_LIMIT_TOO_BIG = "dou.split.limit_too_big"
        const val KEY_EMPTY = "dou.split.empty"
        const val KEY_NO_SEGMENT = "dou.split.no_segment"
        const val KEY_HARD_CUT = "dou.split.hard_cut"
    }
}
