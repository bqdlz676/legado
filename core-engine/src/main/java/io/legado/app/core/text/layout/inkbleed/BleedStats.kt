package io.legado.app.core.text.layout.inkbleed

import kotlin.math.abs

/**
 * 一帧洇墨对账统计：场尺寸、八类标记次数、平均墨量前后、能量进出总量、最大单点变化。
 * 计数由接线层把规格 / 核 / 卷积 / 增益四段标记汇总进 [BleedMarks] 后传入；
 * 均值 / 能量 / 单点变化在本件按前后两场复算，空场记 0 不除零。
 */
data class BleedStats(
    val width: Int,
    val height: Int,
    val invalidCount: Int,
    val clampedCount: Int,
    val dryCount: Int,
    val identityCount: Int,
    val denormCount: Int,
    val clampedEdgeCount: Int,
    val leakCount: Int,
    val emptyCount: Int,
    val averageInkBefore: Double,
    val averageInkAfter: Double,
    val energyIn: Double,
    val energyOut: Double,
    val maxPointChange: Double,
) {
    companion object {
        /**
         * @param before 扩散 / 增益前覆盖率场。
         * @param after 处理后覆盖率场。
         * @param width 场宽。
         * @param height 场高。
         * @param marks 四段标记累计次数。
         */
        fun of(
            before: List<Double>,
            after: List<Double>,
            width: Int,
            height: Int,
            marks: BleedMarks,
        ): BleedStats {
            val n = before.size
            val m = after.size
            val averageIn = if (n == 0) 0.0 else before.sum() / n
            val averageOut = if (m == 0) 0.0 else after.sum() / m
            val shared = minOf(n, m)
            val maxChange = if (shared == 0) {
                0.0
            } else {
                (0 until shared).maxOf { abs(after[it] - before[it]) }
            }
            return BleedStats(
                width = width,
                height = height,
                invalidCount = marks.invalid,
                clampedCount = marks.clamped,
                dryCount = marks.dry,
                identityCount = marks.identity,
                denormCount = marks.denorm,
                clampedEdgeCount = marks.clampedEdge,
                leakCount = marks.leak,
                emptyCount = marks.empty,
                averageInkBefore = averageIn,
                averageInkAfter = averageOut,
                energyIn = before.sum(),
                energyOut = after.sum(),
                maxPointChange = maxChange,
            )
        }
    }
}

/**
 * 四段标记累计桶：接线层逐段累加后整体传入统计，本层不扫全量历史。
 * 各计数语义与对应回执字段一一对应。
 */
data class BleedMarks(
    val invalid: Int = 0,
    val clamped: Int = 0,
    val dry: Int = 0,
    val identity: Int = 0,
    val denorm: Int = 0,
    val clampedEdge: Int = 0,
    val leak: Int = 0,
    val empty: Int = 0,
)
