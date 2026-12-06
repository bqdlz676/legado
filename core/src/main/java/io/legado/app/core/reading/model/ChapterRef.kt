package io.legado.app.core.reading.model

/**
 * 章节只读引用：章序号、标题、全书字符偏移半开区间 `[startOffset, endOffset)`。
 *
 * 半开口径与排版分页对齐：左端点属于本章，右端点属于下一章；偏移落在章尾边界时
 * 不计入本章，避免翻页 / 高亮查询在边界上重复命中两章。区间反转（end <= start）
 * 视为空章，[length] 记 0，不出现负长章把上层统计带飞。
 *
 * @param index 章序号，从 0 起，与章表下标一致
 * @param title 章标题原文，不做截断 / 清洗
 * @param startOffset 本章首字在全书中的字符偏移（含）
 * @param endOffset 本章末字之后的偏移（不含）
 */
data class ChapterRef(
    val index: Int,
    val title: String,
    val startOffset: Int,
    val endOffset: Int,
) {

    /** 章内字数 = 半开区间长度；反转 / 空区间记 0。 */
    val length: Int
        get() = (endOffset - startOffset).coerceAtLeast(0)

    /**
     * 偏移是否落在本章。
     *
     * 含左端点、不含右端点：`startOffset <= offset < endOffset`；章外偏移一律 false，
     * 调用方再按章表顺序决定是贴首章还是贴末章，本类不就近折位。
     */
    fun contains(offset: Int): Boolean = offset >= startOffset && offset < endOffset
}
