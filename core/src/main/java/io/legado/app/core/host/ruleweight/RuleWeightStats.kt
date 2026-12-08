package io.legado.app.core.host.ruleweight

/**
 * 线压分量测算结果。
 *
 * relief：立体感整数近似，取值 0..100；broken：线宽是否超过栏距六分之一而压断；
 * suggestedLineWidth：建议线宽，压断时取栏距六分之一，否则沿用原线宽；
 * pressDepth：参与测算的压深档位（越界时已截断到 100）；lineWidth：输入线宽。
 */
data class RuleWeightStats(
    val relief: Int,
    val broken: Boolean,
    val suggestedLineWidth: Long,
    val pressDepth: Int,
    val lineWidth: Long
)
