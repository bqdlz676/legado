package io.legado.app.core.text.layout.range

/**
 * 选区锚点：章序号 + 行序号 + 行内字偏移，三段字典序定位一个字间位置。
 *
 * 〔无效口径〕三段任一为负即 [invalid]：空锚不参与区间构造、拆分与合并，
 * 上游拿到 invalid 锚点不得做序比较或落高亮。
 *
 * 〔比较口径〕按（章、行、字）三段字典序：先比章，章同比行，行同比偏移；
 * 三段全等判 [equal]。锚点只承载位置，不自带行长，跨章跨行字数换算归排版行表。
 */
data class Anchor(
    val chapterIndex: Int,
    val lineIndex: Int,
    val charOffset: Int,
) : Comparable<Anchor> {

    /** 任一坐标为负即无效；空锚不参与选区几何。 */
    val invalid: Boolean
        get() = chapterIndex < 0 || lineIndex < 0 || charOffset < 0

    override fun compareTo(other: Anchor): Int {
        if (chapterIndex != other.chapterIndex) return chapterIndex.compareTo(other.chapterIndex)
        if (lineIndex != other.lineIndex) return lineIndex.compareTo(other.lineIndex)
        return charOffset.compareTo(other.charOffset)
    }

    /** 本锚点早于另一锚点。 */
    fun before(other: Anchor): Boolean = compareTo(other) < 0

    /** 本锚点晚于另一锚点。 */
    fun after(other: Anchor): Boolean = compareTo(other) > 0

    /** 两锚点三段全等。 */
    fun equal(other: Anchor): Boolean = compareTo(other) == 0
}
