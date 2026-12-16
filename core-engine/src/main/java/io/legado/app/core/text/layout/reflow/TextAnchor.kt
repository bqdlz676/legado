package io.legado.app.core.text.layout.reflow

/**
 * 正文锚：章节序 + 段序 + 段内字符偏移，版式无关的阅读位置落点。
 *
 * 为什么锚与版式解耦：字号、横竖排、分页密度都会改页与行，但「第几章第几段第几个字」
 * 不随版式变；切换版式时先把旧页/行收成锚，再用新版式映射把锚放回新页/行，避免
 * 直接按页序平移导致的跳章跳段。
 *
 * 口径：三个分量均为 0-based；任一入参为负即钳到 0 并置 [clamped]=true，
 * 钳制不抛异常——上游脏数据（越界偏移、空章号）只降级不崩。
 */
data class TextAnchor(
    val chapterIndex: Int,
    val paragraphIndex: Int,
    val charOffsetInParagraph: Int,
    val clamped: Boolean = false,
) : Comparable<TextAnchor> {

    companion object {
        /** 构造入口：负值分量钳 0；只要有一次钳制，[clamped] 即置 true。 */
        fun of(chapterIndex: Int, paragraphIndex: Int, charOffsetInParagraph: Int): TextAnchor {
            val clamped = chapterIndex < 0 || paragraphIndex < 0 || charOffsetInParagraph < 0
            return TextAnchor(
                chapterIndex = chapterIndex.coerceAtLeast(0),
                paragraphIndex = paragraphIndex.coerceAtLeast(0),
                charOffsetInParagraph = charOffsetInParagraph.coerceAtLeast(0),
                clamped = clamped,
            )
        }
    }

    /** 收敛比较：章 → 段 → 段内偏移，字典序；用于进度排序、二分查找最近锚点。 */
    override fun compareTo(other: TextAnchor): Int {
        chapterIndex.compareTo(other.chapterIndex).let { if (it != 0) return it }
        paragraphIndex.compareTo(other.paragraphIndex).let { if (it != 0) return it }
        return charOffsetInParagraph.compareTo(other.charOffsetInParagraph)
    }
}
