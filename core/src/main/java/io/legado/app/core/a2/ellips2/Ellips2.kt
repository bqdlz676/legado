package io.legado.app.core.a2.ellips2

import kotlin.math.floor

/**
 * 省略裁剪内核：首尾省略、保头保尾比例、按字符与按词两种口径、省略号样式。
 *
 * 与既有 trunc2（显示宽度预算前缀截断）职责分离：本包只做头 / 尾保留比例裁剪与
 * 省略号落位，不测显示宽度、不做词内回退排版；纯函数、不可变入参出参；
 * 不读文件、不联网、不持线程、无可变全局。
 */
object Ellips2 {

    /**
     * 按保留比例裁剪文本。
     *
     * @param maxLen 保留内容预算（字符数或词数，不含省略号）
     * @param headRatio 头部占预算比例，取值 [0,1]
     * @param tailRatio 尾部占预算比例，取值 [0,1]
     * @param metric 裁剪口径：按字符 / 按词
     * @param style 省略号样式
     * @param side 保留侧：保头保尾 / 只保头 / 只保尾
     */
    fun clip(
        text: String,
        maxLen: Int,
        headRatio: Double = 0.5,
        tailRatio: Double = 0.5,
        metric: EllipsMetric2 = EllipsMetric2.CHAR,
        style: EllipsStyle2 = EllipsStyle2.SINGLE,
        side: ClipSide2 = ClipSide2.BOTH,
    ): EllipsResult2 {
        if (text.isEmpty() || maxLen < 0 ||
            headRatio < 0.0 || headRatio > 1.0 ||
            tailRatio < 0.0 || tailRatio > 1.0
        ) {
            return EllipsResult2(text, "", "", "", 0, 0, metric, side, MarkE2.INVALID)
        }

        val units = when (metric) {
            EllipsMetric2.CHAR -> text.length
            EllipsMetric2.WORD -> Words2.wordCount(text)
        }
        if (units <= maxLen) {
            return EllipsResult2(text, text, "", "", units, 0, metric, side, MarkE2.PLAIN)
        }

        val totalRatio = headRatio + tailRatio
        var headBudget = if (totalRatio > 0.0) {
            floor(maxLen * headRatio / totalRatio).toInt()
        } else {
            maxLen / 2
        }
        var tailBudget = maxLen - headBudget
        if (side == ClipSide2.HEAD_ONLY) tailBudget = 0
        if (side == ClipSide2.TAIL_ONLY) headBudget = 0

        var mark = MarkE2.PLAIN
        var effectiveMetric = metric

        if (metric == EllipsMetric2.WORD) {
            val words = Words2.splitWords(text)
            if (words.size < 2 && side == ClipSide2.BOTH) {
                // 单词串无头尾断点可分，回退字符口径，记推定。
                effectiveMetric = EllipsMetric2.CHAR
                mark = MarkE2.ASSUMED
            } else {
                val headWords = words.take(headBudget)
                var tailWords = if (tailBudget > 0) words.takeLast(tailBudget) else emptyList()
                var clamped = false
                if (headBudget > words.size) {
                    headBudget = words.size
                    clamped = true
                }
                val overlap = headWords.isNotEmpty() && tailWords.isNotEmpty() &&
                    headBudget + tailBudget > words.size
                if (overlap) {
                    val keepTail = (words.size - headWords.size).coerceAtLeast(0)
                    tailWords = if (keepTail > 0) words.takeLast(keepTail) else emptyList()
                    clamped = true
                }
                if (clamped) mark = MarkE2.CLAMPED
                return assemble(
                    text, headWords.joinToString(" "), tailWords.joinToString(" "),
                    style.symbol, headWords.size, tailWords.size,
                    effectiveMetric, side, mark,
                )
            }
        }

        // 字符口径落刀。
        val headChars = headBudget.coerceAtMost(text.length)
        val tailChars = tailBudget.coerceAtMost(text.length - headChars)
        val clamped = headChars < headBudget || tailChars < tailBudget || maxLen == 0
        if (clamped) mark = worst(mark, MarkE2.CLAMPED)
        val head = text.substring(0, headChars)
        val tail = text.substring(text.length - tailChars)
        return assemble(
            text, head, tail, style.symbol, headChars, tailChars,
            effectiveMetric, side, mark,
        )
    }

    /** 回执组装：按保留侧拼展示串（展示串由 head / tail / ellipsis 派生，不单独存字段）。 */
    private fun assemble(
        text: String,
        head: String,
        tail: String,
        ellipsis: String,
        keptHead: Int,
        keptTail: Int,
        metric: EllipsMetric2,
        side: ClipSide2,
        mark: MarkE2,
    ): EllipsResult2 = EllipsResult2(
        text = text,
        head = head,
        tail = tail,
        ellipsis = ellipsis,
        keptHead = keptHead,
        keptTail = keptTail,
        metric = metric,
        side = side,
        mark = mark,
    )

    /** 标记轻重优先级：invalid > clamped > assumed > plain。 */
    private fun worst(a: MarkE2, b: MarkE2): MarkE2 {
        val rank = mapOf(MarkE2.PLAIN to 0, MarkE2.ASSUMED to 1, MarkE2.CLAMPED to 2, MarkE2.INVALID to 3)
        return if ((rank[a] ?: 0) >= (rank[b] ?: 0)) a else b
    }
}
