package io.legado.app.core.a2.voiceuse2

import kotlin.math.max
import kotlin.math.min

/**
 * 一次音高/语速映射结果。
 *
 * @param pitch 钳制后的音高（0.5–2.0）
 * @param rate 钳制后的语速（0.5–3.0）
 * @param clamped true＝音高或语速原本越界，已被收口到边界
 * @param invalid true＝输入非有限值（NaN/无穷），已回退中性默认，结果不可信
 */
data class VoiceParams(
    val pitch: Double,
    val rate: Double,
    val clamped: Boolean,
    val invalid: Boolean,
)

/**
 * 音高与语速映射：音高 0.5–2.0、语速 0.5–3.0，越界钳制标 clamped。
 *
 * 为什么越界是钳到边界而不是拒绝合成：TTS 引擎对超界参数通常直接丢默认或报错，
 * 本层先收口到最近可用边界并标 [VoiceParams.clamped]，上层据此提示用户参数被改过；
 * 非有限值无法比较大小，单独走 invalid 支路，不参与钳制。
 */
object Pitch {

    const val PITCH_MIN = 0.5
    const val PITCH_MAX = 2.0
    const val RATE_MIN = 0.5
    const val RATE_MAX = 3.0

    /** 非法输入回退的中性默认：音高语速都取 1.0（原样）。 */
    const val NEUTRAL = 1.0

    fun map(pitch: Double, rate: Double): VoiceParams {
        if (!pitch.isFinite() || !rate.isFinite()) {
            return VoiceParams(NEUTRAL, NEUTRAL, clamped = false, invalid = true)
        }
        val clampedPitch = min(max(pitch, PITCH_MIN), PITCH_MAX)
        val clampedRate = min(max(rate, RATE_MIN), RATE_MAX)
        val clamped = clampedPitch != pitch || clampedRate != rate
        return VoiceParams(clampedPitch, clampedRate, clamped, invalid = false)
    }
}
