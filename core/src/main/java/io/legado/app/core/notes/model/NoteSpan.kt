package io.legado.app.core.notes.model

/**
 * 原文定位片段：章序 + 半开字符区间 `[charStart, charEnd)` + 原文摘录。
 *
 * 〔起止口径〕与既有 text 侧划线件同口径：半开区间，`end ≤ start` 不含任何字，判非法；
 * 反向拖选先归一到 [lo] / [hi] 供比较，合法性仍以裸区间为准，不替入参翻正。
 *
 * @property chapterIndex 章序（0 起；跨章片段归起点章，跨章拆分归上层）。
 * @property charStart 起始字符下标（含）。
 * @property charEnd 结束字符下标（不含）。
 * @property excerpt 原文片段快照；可空串，摘录回填与下标截取由上层负责，本层不截文本。
 */
data class NoteSpan(
    val chapterIndex: Int,
    val charStart: Int,
    val charEnd: Int,
    val excerpt: String = "",
) {

    /** 归一化较小端（含）。 */
    val lo: Int get() = minOf(charStart, charEnd)

    /** 归一化较大端（不含）。 */
    val hi: Int get() = maxOf(charStart, charEnd)

    /**
     * 覆盖字数：按裸区间算 `charEnd - charStart`，反向拖选得负数、点区间得 0，
     * 不替入参翻正（翻正只服务 [lo] / [hi] 的比较口径）；是否合法另看 [invalid]。
     */
    val length: Int get() = charEnd - charStart

    /** 非法区间：章序为负、起点为负，或 `end ≤ start`。非法件不进分组与引用表。 */
    val invalid: Boolean get() =
        chapterIndex < 0 || charStart < 0 || charEnd <= charStart

    /**
     * 下标是否落在本章给定长度内；端点按半开口径校验 `[0, textLength]`。
     * 章长未知时不调用本判；调用方应先确认 [invalid] 为 false。
     */
    fun within(textLength: Int): Boolean =
        !invalid && charStart >= 0 && charEnd <= textLength

    /** 同章同区间判定：按归一化端比对，反向拖选不算两段。 */
    fun sameRangeAs(other: NoteSpan): Boolean =
        chapterIndex == other.chapterIndex && lo == other.lo && hi == other.hi
}
