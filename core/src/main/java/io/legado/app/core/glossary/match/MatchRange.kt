package io.legado.app.core.glossary.match

/**
 * 命中区间：start 含、end 不含（半开区间），与 Kotlin 字符串切片口径一致。
 * 适用条件：区间合法性由调用方保证；overlaps 只做端点相交判断。
 */
data class MatchRange(
    val start: Int,
    val end: Int,
    val termId: String
) {

    /** 与另一区间是否相交；端点相邻（end==start）不算重叠，避免误杀邻接命中。 */
    fun overlaps(o: MatchRange): Boolean = start < o.end && o.start < end
}
