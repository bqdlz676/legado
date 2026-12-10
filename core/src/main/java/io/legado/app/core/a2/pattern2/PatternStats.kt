package io.legado.app.core.a2.pattern2

/**
 * 纹样画像只读快照：母题数、open/clamped/partial/invalid 计数、平均阶数、总格点数。
 *
 * 为什么用不可变快照：计数在生成与铺贴链路里持续累加，直接暴露可变字段会让上层读到
 * 半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param motifCount 已记录母题次数
 * @param open 开口母题次数
 * @param clamped 接缝越界被钳次数
 * @param partial 含零头的铺贴次数
 * @param invalid 阶数非法的母题次数
 * @param averageOrder 平均阶数；无母题为 0，不除零
 * @param totalGridPoints 累计格点总数
 */
data class PatternStats(
    val motifCount: Long,
    val open: Long,
    val clamped: Long,
    val partial: Long,
    val invalid: Long,
    val averageOrder: Double,
    val totalGridPoints: Int,
) {

    companion object {
        /** 空基线：七项归零，避免下游对 null 快照拆字段。 */
        val Empty: PatternStats = PatternStats(0, 0, 0, 0, 0, 0.0, 0)
    }
}

/**
 * 可变累加器：母题回执与铺贴回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数与求均值，母题生成归 [Motif]、铺贴排布归 [Tile]。
 */
class PatternStatsRecorder {

    private var motifCount = 0L
    private var open = 0L
    private var clamped = 0L
    private var partial = 0L
    private var invalid = 0L
    private var orderSum = 0L
    private var totalGridPoints = 0

    /** 上报一次母题：累计 open/invalid 支路、阶数与格点总数。 */
    fun recordMotif(grid: MotifGrid) {
        motifCount++
        if (grid.open) open++
        if (grid.invalid) invalid++
        orderSum += grid.order
        totalGridPoints += grid.points.size
    }

    /** 上报一次铺贴：累计 clamped/partial 支路次数。 */
    fun recordTile(placement: TilePlacement) {
        if (placement.clamped) clamped++
        if (placement.partial) partial++
    }

    /** 取当前计数只读快照；平均阶数按母题次数摊，无母题返 0 不除零。 */
    fun snapshot(): PatternStats {
        val averageOrder = if (motifCount == 0L) 0.0 else orderSum.toDouble() / motifCount
        return PatternStats(
            motifCount = motifCount,
            open = open,
            clamped = clamped,
            partial = partial,
            invalid = invalid,
            averageOrder = averageOrder,
            totalGridPoints = totalGridPoints,
        )
    }
}
