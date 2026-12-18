package io.legado.app.core.world

/**
 * 雾过渡曲线参数（纯 JVM 纯函数，不读时钟、不持有可变状态）。
 *
 * 口径（总纲 §三「雾过渡曲线：fog_start、fog_end、fog_color、初始雾、中间持续时间、最大时间」）：
 * - [initialFog]：过渡起点雾浓度 0..1；
 * - [midDurationMs]：中间持续时间——起点浓度平台保持段（毫秒）；
 * - [maxTimeMs]：最大时间——雾浓度收敛到满雾的总时长（毫秒）。
 *
 * 不变量：`maxTimeMs > midDurationMs ≥ 0`；给定非法时长在解析侧回落内置默认，
 * 曲线函数自身再做一次防御性钳制，绝不除零、绝不穿透出 [0,1]。
 */
data class FogTransition(
    /** 起点雾浓度 0..1。 */
    val initialFog: Double,
    /** 中间持续时间（毫秒）：起点浓度平台保持段。 */
    val midDurationMs: Long,
    /** 最大时间（毫秒）：收敛到满雾的总时长，必须大于中间持续时间。 */
    val maxTimeMs: Long,
) {
    companion object {
        /** 默认起点雾浓度：晴空基线，不起雾。 */
        const val DEFAULT_INITIAL_FOG: Double = 0.0

        /** 默认中间持续时间：无平台段，直接起升。 */
        const val DEFAULT_MID_DURATION_MS: Long = 0L

        /** 默认最大时间：1 秒内收敛到满雾。 */
        const val DEFAULT_MAX_TIME_MS: Long = 1000L

        /** 内置兜底过渡：整段 fog_transition 对象缺失 / 畸形时整体回落。 */
        val FALLBACK: FogTransition = FogTransition(
            initialFog = DEFAULT_INITIAL_FOG,
            midDurationMs = DEFAULT_MID_DURATION_MS,
            maxTimeMs = DEFAULT_MAX_TIME_MS,
        )

        /**
         * 按字段解析对象表；缺字段 / 非法值逐字段回落内置默认。
         * 时长不变量 `maxTime > mid ≥ 0` 守不住时，时长两列整体回落默认，不把非法曲线带进快照。
         */
        internal fun parse(root: Map<String, Any?>?): FogTransition {
            if (root == null) return FALLBACK
            val initial = WorldJson.num(root["initial_fog"])
                ?.takeIf { it.isFinite() }
                ?.coerceIn(0.0, 1.0)
                ?: DEFAULT_INITIAL_FOG
            val mid = WorldJson.num(root["mid_duration_ms"])
                ?.takeIf { it.isFinite() && it >= 0.0 }
                ?.toLong()
                ?: DEFAULT_MID_DURATION_MS
            val max = WorldJson.num(root["max_time_ms"])
                ?.takeIf { it.isFinite() && it >= 0.0 }
                ?.toLong()
                ?: DEFAULT_MAX_TIME_MS
            if (max <= mid) return FALLBACK
            return FogTransition(
                initialFog = initial,
                midDurationMs = mid,
                maxTimeMs = max,
            )
        }

        /**
         * 纯函数雾曲线：流逝时长 → 雾浓度 0..1。
         *
         * 分段口径：
         * 1. `elapsed ≤ 0`：起点之前，回落 [initialFog]；
         * 2. `0 < elapsed ≤ midDurationMs`：中间平台段，保持 [initialFog]；
         * 3. `mid < elapsed < maxTime`：smoothstep 从 [initialFog] 升到 1；
         * 4. `elapsed ≥ maxTime`：满雾饱和，输出 1。
         *
         * 边界断言：任何输入输出都钳在 [0,1]；时长非法（max ≤ mid）时按无平台段处理，不除零。
         */
        fun fogCurve(
            elapsedMs: Long,
            initialFog: Double,
            midDurationMs: Long,
            maxTimeMs: Long,
        ): Double {
            val initial = initialFog.coerceIn(0.0, 1.0)
            val mid = midDurationMs.coerceAtLeast(0L)
            val max = maxTimeMs.coerceAtLeast(0L)
            // 守不住 max > mid：退化为无平台段，避免除零。
            val rampStart = if (max > mid) mid else 0L
            val rampLen = (max - rampStart).coerceAtLeast(1L)

            if (elapsedMs <= 0L) return initial
            if (elapsedMs <= rampStart) return initial
            if (elapsedMs >= max) return 1.0

            val t = ((elapsedMs - rampStart).toDouble() / rampLen.toDouble())
                .coerceIn(0.0, 1.0)
            val smooth = t * t * (3.0 - 2.0 * t)
            return (initial + (1.0 - initial) * smooth).coerceIn(0.0, 1.0)
        }

        /** 重载：直接按 [FogTransition] 参数取曲线。 */
        fun fogCurve(elapsedMs: Long, transition: FogTransition): Double =
            fogCurve(
                elapsedMs = elapsedMs,
                initialFog = transition.initialFog,
                midDurationMs = transition.midDurationMs,
                maxTimeMs = transition.maxTimeMs,
            )
    }
}
