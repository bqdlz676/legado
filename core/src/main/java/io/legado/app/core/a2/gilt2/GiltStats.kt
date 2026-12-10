package io.legado.app.core.a2.gilt2

/**
 * 描金画像只读快照：箔片数、noSheen/wrapped/clamped/invalid 计数、平均金属度、平均高光强度。
 *
 * 为什么用不可变快照：计数在贴箔与扫光链路里持续累加，直接暴露可变字段会让上层读到
 * 半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param leafCount 已记录箔片次数
 * @param noSheen 背光侧无高光次数
 * @param wrapped 角度越界被归一次数
 * @param clamped 金属度越界被钳次数
 * @param invalid 箔片尺寸非法次数
 * @param averageMetal 平均金属度；无箔片为 0，不除零
 * @param averageSheen 平均高光强度；无扫光为 0，不除零
 */
data class GiltStats(
    val leafCount: Long,
    val noSheen: Long,
    val wrapped: Long,
    val clamped: Long,
    val invalid: Long,
    val averageMetal: Double,
    val averageSheen: Double,
) {

    companion object {
        /** 空基线：七项归零，避免下游对 null 快照拆字段。 */
        val Empty: GiltStats = GiltStats(0, 0, 0, 0, 0, 0.0, 0.0)
    }
}

/**
 * 可变累加器：箔片回执与扫光回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数与求均值，箔片核定归 [Leaf]、高光计算归 [Sheen]。
 */
class GiltStatsRecorder {

    private var leafCount = 0L
    private var noSheen = 0L
    private var wrapped = 0L
    private var clamped = 0L
    private var invalid = 0L
    private var metalSum = 0.0
    private var sheenSum = 0.0
    private var sheenCalls = 0L

    /** 上报一片金箔：累计 invalid/clamped 支路与金属度均值分子。 */
    fun recordLeaf(leaf: Leaf) {
        leafCount++
        if (leaf.invalid) invalid++
        if (leaf.clamped) clamped++
        metalSum += leaf.metal
    }

    /** 上报一次扫光：累计 noSheen/wrapped 支路与高光强度均值分子。 */
    fun recordSheen(result: SheenResult) {
        sheenCalls++
        if (result.noSheen) noSheen++
        if (result.wrapped) wrapped++
        sheenSum += result.intensity
    }

    /** 取当前计数只读快照；均值按各自调用次数摊，无调用返 0 不除零。 */
    fun snapshot(): GiltStats {
        val averageMetal = if (leafCount == 0L) 0.0 else metalSum / leafCount
        val averageSheen = if (sheenCalls == 0L) 0.0 else sheenSum / sheenCalls
        return GiltStats(
            leafCount = leafCount,
            noSheen = noSheen,
            wrapped = wrapped,
            clamped = clamped,
            invalid = invalid,
            averageMetal = averageMetal,
            averageSheen = averageSheen,
        )
    }
}
