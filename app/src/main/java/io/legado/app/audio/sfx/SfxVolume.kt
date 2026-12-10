package io.legado.app.audio.sfx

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
     * 档位是否可听：钳制后大于 [MIN_LEVEL] 即视为有声；零档走静音降级。
     */
    fun isAudible(level: Int): Boolean = clampLevel(level) > MIN_LEVEL
}
