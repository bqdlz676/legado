package io.legado.app.ui.map.season

import kotlin.math.roundToInt

/**
 * 季节雾过渡参数（UI 装配层纯 JVM 模型，对齐 core world 雾曲线口径）。
 *
 * 为什么 UI 层另立模型：core 雾曲线只携时间轴参数；本单按规格 MAP-SEASON-01 再挂
 * 雾起距离、雾满距离与雾色 ARGB，供天气混合器逐季取数。本类型不覆盖、不改 core 同名件，
 * 命名与 core 对齐，装配侧按需选用。
 *
 * 不变量：
 * - fogStart 必须小于 fogEnd，否则曲线视为非法，由构造侧回落；
 * - 两档时长非负，且最大持续时间不得小于中间持续时间；initialFog 钳在 0..1；颜色为任意合法 Int（ARGB 打包）。
 *
 * 纯 JVM：不读时钟、不持可变状态、不接渲染管线。
 */
data class SeasonFogTransition(
    /** 雾起距离（距离单位，沿用既有 SandboxConfig 口径）。 */
    val fogStart: Double,
    /** 雾满距离，必须大于 fogStart。 */
    val fogEnd: Double,
    /** 雾色 ARGB 打包整数。 */
    val fogColorArgb: Int,
    /** 起点雾浓度 0..1。 */
    val initialFog: Double,
    /** 中间持续时间（毫秒）：起点浓度平台保持段。 */
    val intermediateDurationMs: Long,
    /** 最大时间（毫秒）：雾浓度收敛到满雾的总时长，不得小于中间持续时间；相等即无平台段，视为合法。 */
    val maxDurationMs: Long,
) {
    /** 进度采样结果：当前雾浓度与当前雾色。 */
    data class FogSample(
        /** 雾浓度 0..1。 */
        val concentration: Double,
        /** 当前雾色 ARGB。 */
        val colorArgb: Int,
    )

    /** 不变量自检：起点小于终点、时长非负、最大时长不小于中间时长；false 表示该曲线不能直接进渲染。 */
    val isValid: Boolean
        get() = fogStart < fogEnd && intermediateDurationMs >= 0L && maxDurationMs >= 0L &&
            maxDurationMs >= intermediateDurationMs

    /**
     * 按进度采样雾曲线。
     *
     * 分段口径：
     * 1. progress 落在中间平台段（相对最大时间的前 intermediateDurationMs 占比）：保持 initialFog；
     * 2. 越过平台段到最大时间：smoothstep 从 initialFog 升到 1；
     * 3. 到达最大时间：饱和满雾 1。
     *
     * 边界：progress 越界钳到 0..1；NaN 与无穷按 0 处理；任何输出浓度都钳在 0..1，绝不除零。
     * 确定性：同输入恒同输出，不依赖时钟与遍历序。
     */
    fun at(progress: Float): FogSample {
        val p = when {
            progress.isNaN() -> 0.0
            progress.isInfinite() -> 0.0
            else -> progress.coerceIn(0f, 1f).toDouble()
        }
        val initial = initialFog.coerceIn(0.0, 1.0)
        val mid = intermediateDurationMs.coerceAtLeast(0L).toDouble()
        val maxT = maxDurationMs.coerceAtLeast(0L).toDouble()
        // 守不住 max 大于 mid：退化为无平台段，避免除零。
        val rampStart = if (maxT > mid) mid else 0.0
        val rampLen = maxT - rampStart
        val elapsed = p * maxT.coerceAtLeast(1.0)

        val concentration = when {
            elapsed <= 0.0 -> initial
            elapsed <= rampStart -> initial
            rampLen <= 0.0 -> 1.0
            elapsed >= maxT -> 1.0
            else -> {
                val t = ((elapsed - rampStart) / rampLen).coerceIn(0.0, 1.0)
                val smooth = t * t * (3.0 - 2.0 * t)
                (initial + (1.0 - initial) * smooth).coerceIn(0.0, 1.0)
            }
        }
        return FogSample(concentration, fogColorArgb)
    }

    companion object {
        /** 默认雾起距离：沿用既有 SandboxConfig 260 单位口径。 */
        const val DEFAULT_FOG_START: Double = 260.0

        /** 默认雾满距离：必须大于起点，900 单位为兜底基线。 */
        const val DEFAULT_FOG_END: Double = 900.0

        /** 默认起点雾浓度：晴空基线，不起雾。 */
        const val DEFAULT_INITIAL_FOG: Double = 0.0

        /** 默认中间持续时间：无平台段，直接起升。 */
        const val DEFAULT_MID_DURATION_MS: Long = 0L

        /** 默认最大时间：1 秒内收敛到满雾。 */
        const val DEFAULT_MAX_DURATION_MS: Long = 1000L

        /** 默认雾色 ARGB：中性灰白，四季未指明时不偏任何季节色调。 */
        const val DEFAULT_FOG_COLOR_ARGB: Int = 0xFFE8ECEF.toInt()

        /** 内置兜底过渡：整段雾配置缺失或畸形时整体回落。 */
        val FALLBACK: SeasonFogTransition = SeasonFogTransition(
            fogStart = DEFAULT_FOG_START,
            fogEnd = DEFAULT_FOG_END,
            fogColorArgb = DEFAULT_FOG_COLOR_ARGB,
            initialFog = DEFAULT_INITIAL_FOG,
            intermediateDurationMs = DEFAULT_MID_DURATION_MS,
            maxDurationMs = DEFAULT_MAX_DURATION_MS,
        )

        /**
         * 解析十六进制颜色为 ARGB Int。
         *
         * 支持六位 RRGGBB（补满不透明 alpha）与八位 AARRGGBB；空白、井号以外的坏串回落 default。
         */
        fun parseArgb(hex: String?, default: Int): Int {
            val raw = hex?.trim().orEmpty().removePrefix("#")
            val value = raw.toIntOrNull(16) ?: return default
            return when (raw.length) {
                6 -> (0xFF shl 24) or (value and 0x00FFFFFF)
                8 -> value
                else -> default
            }
        }

        /**
         * 两个 ARGB 颜色按通道线性插值；t 钳在 0..1。
         * 用于两季雾色 / 天空色调在混合进度下的逐帧过渡。
         */
        fun lerpArgb(a: Int, b: Int, t: Double): Int {
            val k = t.coerceIn(0.0, 1.0)
            val ar = (a ushr 24) and 0xFF
            val ag = (a ushr 16) and 0xFF
            val ab = (a ushr 8) and 0xFF
            val aa = a and 0xFF
            val br = (b ushr 24) and 0xFF
            val bg = (b ushr 16) and 0xFF
            val bb = (b ushr 8) and 0xFF
            val ba = b and 0xFF
            fun mix(x: Int, y: Int) = (x + (y - x) * k).roundToInt().coerceIn(0, 255)
            return (mix(ar, br) shl 24) or (mix(ag, bg) shl 16) or (mix(ab, bb) shl 8) or mix(aa, ba)
        }
    }
}
