package io.legado.app.core.paginate.pager

/**
 * 单页切片：全局行流上的一段半开区间 `[startLine, endLine)`。
 *
 * 〔口径〕行号为跨章全局行号（0 起始），与 [ChapterFlow] 拼接后的行流同系；区间半开，
 * 故 [lineCount] = endLine − startLine。切片不可变，分页结果生成后不就地改动。
 *
 * @param index 页序号（0 起始），与切片在页表中的下标一致
 * @param startLine 区间首行全局行号（含）
 * @param endLine 区间末行全局行号（不含）
 */
data class PageSlice(
    val index: Int,
    val startLine: Int,
    val endLine: Int,
) {

    /** 本页行数；区间倒置（脏数据）时钳为 0，不出现负行数。 */
    val lineCount: Int
        get() = (endLine - startLine).coerceAtLeast(0)
}
