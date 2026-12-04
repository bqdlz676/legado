package io.legado.app.core.a2.candle2

import kotlin.math.PI
import kotlin.math.sin

/**
 * 烛火采样快照。
 *
 * @param amplitude 抖动幅度（越界已钳到 0..1）
 * @param brightness 当前时刻亮度 0..1
 * @param steady 幅度为 0，恒定光不摇
 * @param clamped 幅度越界被钳制
 */
data class FlickerResult(
    val amplitude: Double,
    val brightness: Double,
    val steady: Boolean,
    val clamped: Boolean,
)

/** 烛火摇曳器：多频正弦叠加出亮度抖动，幅度越界钳制。 */
object Flicker {

    /**
     * 采样一时刻的烛火亮度。
     *
     * 幅度 0..1 越界钳制并标 clamped；幅度为 0 标 steady 恒定光。三频正弦加权叠加
     * （低频主摇、中频摆动、高频碎颤），权重和为 1，归一化振荡落在 −1..1，
     * 亮度随幅度在 [1−幅度, 1] 之间起伏。
     */
    fun sample(amplitude: Double, time: Double): FlickerResult {
        val clamped = amplitude < 0.0 || amplitude > 1.0
        val safe = amplitude.coerceIn(0.0, 1.0)
        val steady = safe == 0.0
        val osc = 0.5 * sin(2 * PI * time) +
            0.3 * sin(4 * PI * time + PI / 3) +
            0.2 * sin(6 * PI * time)
        val brightness = (1.0 - safe / 2.0) + (safe / 2.0) * osc
        return FlickerResult(
            amplitude = safe,
            brightness = brightness.coerceIn(0.0, 1.0),
            steady = steady,
            clamped = clamped,
        )
    }
}
