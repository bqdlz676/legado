package io.legado.app.core.text.layout.sentbreak

/**
 * 锚点反查附加标记：越界钳制、正好落在句首。
 */
enum class AnchorFlag { CLAMPED, AT_START }

/**
 * 偏移反查结果：[sentenceIndex] 为句序号，[charIndex] 为句内序号。
 *
 * [charIndex] 相对该句 [Sentence.start] 计；钳到末句尾时为句长（一个越界位）。
 */
data class AnchorHit(
    val sentenceIndex: Int,
    val charIndex: Int,
    val flags: Set<AnchorFlag> = emptySet(),
)

/**
 * 偏移 → 句界反查：给定原文偏移，定位它落在第几句、句内第几字。
 *
 * 口径：
 * - 句表为空判 `invalid`，返回 null；
 * - 偏移小于 0 或超出末句上界，钳到首句 / 末句并标 [AnchorFlag.CLAMPED]；
 * - 偏移正好等于句起点，标 [AnchorFlag.AT_START]；
 * - 句界为半开区间 [start, end)：落在上界的偏移归入下一句句首。
 */
object Anchor {

    fun anchor(sentences: List<Sentence>, charOffset: Int): AnchorHit? {
        if (sentences.isEmpty()) return null

        val totalEnd = sentences.last().end
        if (charOffset < 0) {
            return AnchorHit(0, 0, setOf(AnchorFlag.CLAMPED))
        }
        if (charOffset >= totalEnd) {
            val last = sentences.last()
            return AnchorHit(sentences.lastIndex, last.length, setOf(AnchorFlag.CLAMPED))
        }

        for ((index, sentence) in sentences.withIndex()) {
            if (charOffset < sentence.end) {
                val charIndex = charOffset - sentence.start
                val flags = mutableSetOf<AnchorFlag>()
                if (charOffset == sentence.start) flags.add(AnchorFlag.AT_START)
                return AnchorHit(index, charIndex, flags)
            }
        }

        val last = sentences.last()
        return AnchorHit(sentences.lastIndex, last.length, setOf(AnchorFlag.CLAMPED))
    }
}
