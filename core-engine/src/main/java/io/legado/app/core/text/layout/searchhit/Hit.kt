package io.legado.app.core.text.layout.searchhit

/**
 * 全书检索的一处命中：定位到「第几章 + 章内字符半开区间 + 命中原文」。
 *
 * 〔偏移口径〕`charStart` / `charEnd` 是章内**字符偏移**（0 起始，半开区间
 * `[charStart, charEnd)`），与章节正文字符序列对齐；不按字节偏移，调用方手里若是
 * 字节偏移须先自行折算。命中区间只在本层做定位与相交判定，不承担分页落位——
 * 字内偏移到页内偏移的换算归分页层。
 *
 * 〔非法口径〕章节下标为负、起点为负、终点不大于起点，任一成立即 [invalid]；
 * 扫描器不产出非法命中，非法标记留给上游回填 / 对账时兜底识别，不让脏区间静默混入结果。
 */
data class Hit(
    val chapterIndex: Int,
    val charStart: Int,
    val charEnd: Int,
    val matchedText: String,
) {
    /** 命中跨度（字符数）；区间倒置时为负，调用方应先判 [invalid]。 */
    val length: Int get() = charEnd - charStart

    /** 非法命中：章下标负、起点负、终点不大于起点。 */
    val invalid: Boolean
        get() = chapterIndex < 0 || charStart < 0 || charEnd <= charStart

    /**
     * 两命中是否相交。
     *
     * 〔相交口径〕同章且半开区间有公共字符才算相交；端点相接（一处终点恰为另一处起点）
     * 不算重叠，相邻命中各自独立计数。非法命中不参与相交判定，恒返回 false。
     */
    fun overlaps(other: Hit): Boolean {
        if (invalid || other.invalid) return false
        if (chapterIndex != other.chapterIndex) return false
        return charStart < other.charEnd && other.charStart < charEnd
    }
}
