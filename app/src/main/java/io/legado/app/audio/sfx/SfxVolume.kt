package io.legado.app.audio.sfx

import kotlin.math.pow

/**
 * 音效音量钳制与增益换算（纯 JVM，无 Android 依赖，可直接单测）。
 *
 * 音量口径：档位为整数 0–100，缺省满档 [DEFAULT_LEVEL]；增益 = 档位 / 100，钳制到 [0, 1]。
 * 跟随哪条音量流（STREAM_RINGER / STREAM_MUSIC）规格原文未指定（路线-D27 第七节 F-73
 * 第 4 条），本层只做档位与增益换算，不读系统音量流，选型定前不绑流。
 */
object SfxVolume {

    /** 音量档位下限（静音）。 */
    const val MIN_LEVEL = 0

    /** 音量档位上限（满档）。 */
    const val MAX_LEVEL = 100

    /** 缺省档位：首次安装满档，对齐三态默认全响的口径。 */
    const val DEFAULT_LEVEL = MAX_LEVEL

    /**
     * 档位钳制到 [MIN_LEVEL, MAX_LEVEL]；越界回落边界值，不抛异常。
     */
    fun clampLevel(level: Int): Int = level.coerceIn(MIN_LEVEL, MAX_LEVEL)

    /**
     * 增益钳制到 [0, 1]；供播放层换算左右声道音量。
     */
    fun clampGain(gain: Float): Float = gain.coerceIn(0f, 1f)

    /**
     * 档位换算增益：先钳制档位再除以 [MAX_LEVEL]，返回 [0, 1] 区间浮点。
     */
    fun levelToGain(level: Int): Float = clampLevel(level).toFloat() / MAX_LEVEL

    /**
     * 档位换算**感知**增益（dB 线性插值：0 档静音，100 档 0 dB，相邻 10 档等距 4 dB）。
     *
     * 为什么需要它（判定项 D3 的量化结论）：线性幅度映射 `levelToGain` 下相邻 10 档的响度差
     * 在高段必然塌陷 —— 20·log10(100/90) = 0.915 dB < 3 dB，越往高档越不可辨；全域扫描只有
     * 10→20、20→30 两段 ≥3 dB。这不是调参能救的，属映射函数问题。
     *
     * 口径：增益 = 10^(-40·(1-档位/100)/20)，即把档位等距映射到 [-40 dB, 0 dB]；0 档显式回落 0f
     * （真静音，不是 -40 dB 的极轻音）。与 [levelToGain] 并存：既有线性口径与 `SfxVolumeTest`
     * 断言一字未动，本函数只供播放层改绑。
     *
     * @param level 档位 0–100，越界先经 [clampLevel] 钳制。
     * @return 幅度增益 ∈ [0, 1]。
     */
    fun levelToPerceptualGain(level: Int): Float {
        val clamped = clampLevel(level)
        if (clamped == MIN_LEVEL) return 0f
        val db = -40.0 * (1 - clamped.toDouble() / MAX_LEVEL)
        return 10.0.pow(db / 20.0).toFloat().coerceIn(0f, 1f)
    }

    /**
     * 档位是否可听：钳制后大于 [MIN_LEVEL] 即视为有声；零档走静音降级。
     */
    fun isAudible(level: Int): Boolean = clampLevel(level) > MIN_LEVEL
}
