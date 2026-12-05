package io.legado.app.core.a2.quant2

import kotlin.math.abs

/**
 * quant2 统计画像只读快照。
 *
 * @param rounds 量化上报总次数（标量 + 色 + 位深合计）
 * @param scalarRounds 标量量化次数
 * @param colorRounds 色量化次数
 * @param depthRounds 位深降级次数
 * @param plainCount 正常态次数
 * @param assumedCount 兜底推定态次数
 * @param clampedCount 越界钳制态次数
 * @param invalidCount 非法输入态次数
 * @param totalAbsError 累计 RGB 通道绝对误差（曼哈顿距离之和）
 */
data class Quant2Stats2(
    val rounds: Long,
    val scalarRounds: Long,
    val colorRounds: Long,
    val depthRounds: Long,
    val plainCount: Long,
    val assumedCount: Long,
    val clampedCount: Long,
    val invalidCount: Long,
    val totalAbsError: Long,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: Quant2Stats2 = Quant2Stats2(0, 0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：量化回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；量化口径归 [Quant2]。实例私有状态，不构成可变全局。
 */
class Quant2Stats2Recorder {

    private var rounds = 0L
    private var scalarRounds = 0L
    private var colorRounds = 0L
    private var depthRounds = 0L
    private var plainCount = 0L
    private var assumedCount = 0L
    private var clampedCount = 0L
    private var invalidCount = 0L
    private var totalAbsError = 0L

    /** 上报一条标量量化回执。 */
    fun recordScalar(sample: ScalarQuant2) {
        rounds++
        scalarRounds++
        bucket(sample.mark)
    }

    /** 上报一条色量化回执，累计 RGB 绝对误差。 */
    fun recordColor(sample: ArgbQuant2) {
        rounds++
        colorRounds++
        bucket(sample.mark)
        totalAbsError += sample.channelErrors.sumOf { abs(it).toLong() }
    }

    /** 上报一条位深降级回执，累计 RGB 绝对误差。 */
    fun recordDepth(sample: DepthDowngrade2) {
        rounds++
        depthRounds++
        bucket(sample.mark)
        totalAbsError += sample.channelErrors.sumOf { abs(it).toLong() }
    }

    private fun bucket(mark: Quant2Mark2) {
        when (mark) {
            Quant2Mark2.PLAIN -> plainCount++
            Quant2Mark2.ASSUMED -> assumedCount++
            Quant2Mark2.CLAMPED -> clampedCount++
            Quant2Mark2.INVALID -> invalidCount++
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Quant2Stats2 =
        Quant2Stats2(
            rounds = rounds,
            scalarRounds = scalarRounds,
            colorRounds = colorRounds,
            depthRounds = depthRounds,
            plainCount = plainCount,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
            totalAbsError = totalAbsError,
        )
}
