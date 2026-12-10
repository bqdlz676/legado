package io.legado.app.core.a2.annotate2

/** 两条标注区间的相交关系。 */
enum class SpanRelation {
    /** 互不相交：端点相接也不算重叠。 */
    DISJOINT,

    /** 完全包含：一方区间把另一方整个包住（含两端相等）。 */
    ABSORBED,

    /** 部分重叠：两端互相探出，需取并集合并。 */
    MERGED,
}

/**
 * 一条文本标注区间。
 *
 * @param start 半开区间起点（含）
 * @param end 半开区间终点（不含）
 */
data class AnnotationSpan(
    val start: Int,
    val end: Int,
) {
    /** 区间长度；start>end 的非法构造在归一化前不出现，这里只取非负长。 */
    val length: Int get() = if (end > start) end - start else 0
}

/** 相交判定回执：关系标签 + 取并集后的区间。 */
data class SpanRelationResult(
    val relation: SpanRelation,
    val union: AnnotationSpan,
)

/**
 * 标注区间的重叠判定与合并。
 *
 * 为什么先分「完全包含」再分「部分重叠」：完全包含是冗余标注——外层已覆盖内层，
 * 内层不必再加一条渲染；部分重叠才真正需要取并集摊成一条。两类处置不同，不能糊成
 * 一个「有重叠」。
 */
object SpanRelations {

    /**
     * 判定两条区间的关系，并给出并集区间。
     *
     * @param self 既有标注
     * @param other 新到标注
     */
    fun relate(self: AnnotationSpan, other: AnnotationSpan): SpanRelationResult {
        val union = AnnotationSpan(
            if (self.start <= other.start) self.start else other.start,
            if (self.end >= other.end) self.end else other.end,
        )

        val disjoint = other.end <= self.start || self.end <= other.start
        if (disjoint) return SpanRelationResult(SpanRelation.DISJOINT, union)

        val selfContainsOther = self.start <= other.start && other.end <= self.end
        val otherContainsSelf = other.start <= self.start && self.end <= other.end
        val relation = if (selfContainsOther || otherContainsSelf) {
            SpanRelation.ABSORBED
        } else {
            SpanRelation.MERGED
        }
        return SpanRelationResult(relation, union)
    }
}
