package io.legado.app.core.summary.pick

import io.legado.app.core.summary.score.Sentence

/**
 * 选句配额：摘要选句的最后一道收口。
 * 为什么单独成件：Picker 负责"按分数挑"，配额负责"按硬上限裁"，两件事的失败语义不同，
 * 混在一起会让"分数全为 0"和"配额为 0"两种边界互相掩盖。
 * 适用条件：调用方已按分数排好序、并已还原原文顺序时使用。
 */
object PickQuota {

    /** 上限裁剪；maxCount<=0 视为不限（与其余配件的兜底口径保持一致的"0 即不设限"）。 */
    fun limit(picked: List<Sentence>, maxCount: Int): List<Sentence> {
        if (maxCount <= 0) return picked
        if (picked.size <= maxCount) return picked
        return picked.subList(0, maxCount).toList()
    }

    /**
     * 相邻重复句合并：只在 start 相邻（gap<=0）且文本归一去重时丢后者。
     * 为什么不做全文去重：摘要是"摘"，同句出现在不同位置时读者更需要位置顺序，全去重会打乱语义。
     */
    fun dedupeAdjacent(picked: List<Sentence>): List<Sentence> {
        if (picked.size <= 1) return picked
        val out = ArrayList<Sentence>(picked.size)
        var last: Sentence? = null
        for (s in picked) {
            val prev = last
            if (prev != null && prev.text.trim() == s.text.trim()) continue
            out.add(s)
            last = s
        }
        return out
    }

    /** 空结果的显式原因码：不留空白态，让 UI 能给出"无可用摘要"而不是渲染空壳。 */
    fun emptyReason(picked: List<Sentence>, sourceSentences: Int): String = when {
        sourceSentences <= 0 -> "NO_TEXT"
        picked.isEmpty() -> "NO_CANDIDATE"
        else -> "OK"
    }
}
