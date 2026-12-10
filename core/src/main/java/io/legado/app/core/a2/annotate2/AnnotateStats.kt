package io.legado.app.core.a2.annotate2

/**
 * 标注画像只读快照：标注条数、吸收/合并/同级冲突计数、平均区间长度。
 *
 * 为什么用不可变快照：计数在阅读链路里持续累加，直接暴露可变字段会让上层读到半更新
 * 状态；取快照时刻冻结一帧，各项指标基于同一帧数字对账。
 *
 * @param annotateCount 标注上报总条数
 * @param absorbedCount 被完全包含、作冗余吸收的关系数
 * @param mergedCount 部分重叠、取并集合并的关系数
 * @param conflictCount 同级样式相叠、保留先入者的冲突次数
 * @param avgLength 平均区间长度；无记录时为 0，不除零
 */
data class AnnotateStats(
    val annotateCount: Long,
    val absorbedCount: Long,
    val mergedCount: Long,
    val conflictCount: Long,
    val avgLength: Double,
) {
    companion object {
        /** 空基线：五项归零，避免下游对 null 快照拆字段。 */
        val Empty: AnnotateStats = AnnotateStats(0, 0, 0, 0, 0.0)
    }
}

/**
 * 可变累加器：区间支路、关系支路、样式支路就地递增，取 [snapshot] 冻结一帧上报。
 *
 * 为什么分三个 record 入口：条数与长度来自标注本身，absorbed/merged 来自相交判定，
 * conflict 来自样式裁决，三路数据在不同时机到达；合在一个入口会强迫上层先凑齐再上报。
 */
class AnnotateStatsRecorder {

    private var annotateCount = 0L
    private var absorbedCount = 0L
    private var mergedCount = 0L
    private var conflictCount = 0L
    private var lengthSum = 0L

    /** 上报一条标注：计条数与区间长度。 */
    fun record(span: AnnotationSpan) {
        annotateCount++
        lengthSum += span.length.toLong()
    }

    /** 上报一次相交判定：完全包含计 absorbed，部分重叠计 merged，互不相交不计。 */
    fun recordRelation(result: SpanRelationResult) {
        when (result.relation) {
            SpanRelation.ABSORBED -> absorbedCount++
            SpanRelation.MERGED -> mergedCount++
            SpanRelation.DISJOINT -> Unit
        }
    }

    /** 上报一次样式裁决：仅同级冲突计入 conflict。 */
    fun recordStyle(resolution: StyleResolution) {
        if (resolution.conflict) conflictCount++
    }

    /** 取当前计数只读快照；平均长度按标注条数摊，零记录返 0。 */
    fun snapshot(): AnnotateStats {
        val avg = if (annotateCount == 0L) 0.0 else lengthSum.toDouble() / annotateCount
        return AnnotateStats(
            annotateCount = annotateCount,
            absorbedCount = absorbedCount,
            mergedCount = mergedCount,
            conflictCount = conflictCount,
            avgLength = avg,
        )
    }
}
