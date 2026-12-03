package io.legado.app.core.text.sentence

/**
 * 偏移落句结果：[sentence] 为命中句；[approx] 为 true 表示偏移不在任何句正文区间内
 * （落在标点串 / 句间空隙 / 越界），返回的是最近合法句，上层锚点须按近似口径处理。
 */
data class WindowHit(val sentence: Sentence, val approx: Boolean)

/**
 * 句级偏移定位：给定全文偏移，返回覆盖它的那一句。
 *
 * 命中口径：
 * - 偏移落在句半开区间 `[start, end)` 内 → 精确命中，[WindowHit.approx] = false；
 * - 落在标点 / 句间空隙 → 按到两侧句界的距离取最近句，并列取后一句，[approx] = true；
 * - 越界（offset < 0 或 >= 末句 end）→ 夹到首句 / 末句，[approx] = true。
 *
 * 句列为空时返回 null：没有合法句可回退，调用方按空数据兜底，本件不造占位句。
 */
object SentenceWindow {

    fun locate(sentences: List<Sentence>, offset: Int): WindowHit? {
        if (sentences.isEmpty()) return null

        for (sentence in sentences) {
            if (offset >= sentence.start && offset < sentence.end) {
                return WindowHit(sentence, approx = false)
            }
        }

        if (offset < 0) return WindowHit(sentences.first(), approx = true)
        val last = sentences.last()
        if (offset >= last.end) return WindowHit(last, approx = true)

        // 句间空隙：before = 结束于偏移之前的最后一句；after = 起于偏移之后的第一句。
        var before: Sentence? = null
        var after: Sentence? = null
        for (sentence in sentences) {
            if (sentence.end <= offset) before = sentence
            if (sentence.start > offset && after == null) after = sentence
        }

        val prior = before
        val next = after
        return when {
            prior == null -> WindowHit(next!!, approx = true)
            next == null -> WindowHit(prior, approx = true)
            // 距离前句尾界与后句首界并列时取后一句，避免把标点锚到上一句的尾字上。
            (offset - prior.end) <= (next.start - offset) -> WindowHit(next, approx = true)
            else -> WindowHit(prior, approx = true)
        }
    }
}
