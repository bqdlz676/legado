package io.legado.app.core.text.layout.scrolledge

import kotlin.math.PI
import kotlin.math.sin

/**
 * 边缘起伏：绢帛边沿沿走向做细微正弦起伏，振幅、频率、初相全部由上层按主题注入。
 *
 * 〔闭合口径〕起伏基底在归一走向 [0,1] 上按整周期取值，t=0 与 t=1 同相位，
 * 接缝处不断口；频率以「周期数 / 归一走向」计，非整周期数会在首尾留相位差，
 * 上层注入时须按 周期数 × 边长 折算，本件不替上层取整。
 *
 * 〔钳制口径〕振幅 <0 或非有限值钳 0；频率 ≤0 或非有限值钳 [DEFAULT_FREQ]；
 * 两者任一被钳即标 [clamped]。归一位置 t 越界在 [offsetAt] 内钳回 [0,1]，
 * 并随本次取值一并回传钳制标记。
 */
data class EdgeWave(
    val amplitudePx: Double,
    val freqPerPx: Double,
    val phase: Double = 0.0,
) {

    /** 钳制后的振幅（px）；负值与 NaN 一律收口为 0。 */
    val amplitude: Double = if (!amplitudePx.isFinite() || amplitudePx < 0.0) 0.0 else amplitudePx

    /** 钳制后的频率（周期数 / 归一走向）；非正与 NaN 退回默认值。 */
    val frequency: Double =
        if (!freqPerPx.isFinite() || freqPerPx <= 0.0) DEFAULT_FREQ else freqPerPx

    /** 构造期振幅或频率被钳制。 */
    val clamped: Boolean =
        amplitude != amplitudePx || frequency != freqPerPx

    /**
     * 取归一位置 t 处的边缘偏移（px，相对边沿基线，可正可负）。
     *
     * @param t 归一走向位置；越界钳回 [0,1]，钳制标记并入 [WaveOffset.clamped]。
     */
    fun offsetAt(t: Double): WaveOffset {
        val tClamped = !t.isFinite() || t < 0.0 || t > 1.0
        val tc = if (!t.isFinite()) 0.0 else t.coerceIn(0.0, 1.0)
        val value = amplitude * sin(TWO_PI * frequency * tc + phase)
        return WaveOffset(offset = value, clamped = clamped || tClamped)
    }

    companion object {

        /** 频率兜底值（周期数 / 归一走向）；注入非正时退回，避免零频与负频。 */
        const val DEFAULT_FREQ: Double = 0.05

        private const val TWO_PI: Double = 2.0 * PI
    }
}

/**
 * 单次起伏取样结果。
 *
 * @property offset 边缘偏移（px）；振幅钳 0 时恒为 0。
 * @property clamped 参数或归一位置被钳制过。
 */
data class WaveOffset(
    val offset: Double,
    val clamped: Boolean,
)
