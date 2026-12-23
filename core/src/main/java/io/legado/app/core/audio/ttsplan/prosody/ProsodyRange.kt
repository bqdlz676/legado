package io.legado.app.core.audio.ttsplan.prosody

/**
 * 语速 / 音高取值区间与钳制（纯 JVM）。
 *
 * 为什么存在：TTS 语速、音高倍率有可听边界，越界值要么失真要么引擎报错；本件统一
 * 钳制口径，越界夹到边界并标记，规划器据此留痕，不在多处各写一套边界。
 */
object ProsodyRange {

    /** 语速倍率下限：0.5 倍速（半速），再慢播报拖泥带水。 */
    const val SPEED_MIN: Float = 0.5f

    /** 语速倍率上限：2.0 倍速，再快吐字不清。 */
    const val SPEED_MAX: Float = 2.0f

    /** 音高倍率下限：0.5 倍，再低压嗓失真。 */
    const val PITCH_MIN: Float = 0.5f

    /** 音高倍率上限：2.0 倍，再高尖啸刺耳。 */
    const val PITCH_MAX: Float = 2.0f

    /** 钳制结果：落地值 + 是否被夹过；非有限值由规划器拒绝分支处理，不在此吞掉。 */
    data class ClampResult(val value: Float, val clamped: Boolean)

    /** 钳制语速倍率到 [SPEED_MIN, SPEED_MAX] 闭区间。 */
    fun clampSpeed(raw: Float): ClampResult {
        val out = raw.coerceIn(SPEED_MIN, SPEED_MAX)
        return ClampResult(out, out != raw)
    }

    /** 钳制音高倍率到 [PITCH_MIN, PITCH_MAX] 闭区间。 */
    fun clampPitch(raw: Float): ClampResult {
        val out = raw.coerceIn(PITCH_MIN, PITCH_MAX)
        return ClampResult(out, out != raw)
    }
}
