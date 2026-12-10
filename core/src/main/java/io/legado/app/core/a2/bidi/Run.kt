package io.legado.app.core.a2.bidi

/**
 * 同向连续段。
 *
 * 偏移按 UTF-16 码元记：[start] 含、[endExclusive] 不含，半开区间避免段间重复计数；
 * [neutralRun] 为 true 表示整段被中立 / 标点占满，方向只是借用主方向，未参与强方向裁决。
 */
data class Run(
    val start: Int,
    val endExclusive: Int,
    val direction: Direction,
    val neutralRun: Boolean = false,
) {

    /** 段长：码元个数；BMP 文本与码点数一致，增补字符由上层另算宽。 */
    val length: Int
        get() = endExclusive - start
}

/**
 * 按方向把文本切分为 run 序列。
 *
 * 为什么只做同向连续归并：本层是裁决内核，只回答「哪些码点同向」，显示次序归 Reorder；
 * 不在切分段时把弱字符挪来挪去，避免切分与重排两套口径互相污染。
 */
object BidiRuns {

    /**
     * 切分入口。空文本返回空列表；整段全为中立 / 标点时，返单一 run，方向借 [baseDirection]、
     * 并标 [Run.neutralRun]，供统计与上层识别「没有任何强方向」的整段。
     */
    fun split(text: String, baseDirection: Direction = Direction.LTR): List<Run> {
        if (text.isEmpty()) return emptyList()

        val raw = mutableListOf<Run>()
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            val dir = DirectionClassifier.directionOf(cp)
            val next = i + Character.charCount(cp)
            val last = raw.lastOrNull()
            if (last != null && last.direction == dir) {
                raw[raw.lastIndex] = last.copy(endExclusive = next)
            } else {
                raw.add(Run(start = i, endExclusive = next, direction = dir))
            }
            i = next
        }

        val allNeutral = raw.all { it.direction.weakNeutral }
        if (allNeutral) {
            return listOf(Run(start = 0, endExclusive = text.length, direction = baseDirection, neutralRun = true))
        }
        return raw
    }
}
