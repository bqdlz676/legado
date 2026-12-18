package io.legado.app.ui.map.season

import io.legado.app.core.world.Season
import kotlin.math.roundToLong

/**
 * 分层天气混合器（纯 JVM 纯函数，不读时钟、不持可变状态）。
 *
 * 口径（规格 MAP-SEASON-01「分层天气参数按两份预设与进度混合」）：
 * - 天空盒 / 水面材质是离散素材键：进度过半才切到目标季键，避免半帧挂两个键；
 * - 天空色调、雾色按 ARGB 通道线性插值；
 * - 太阳角度按 0..360 最短弧插值，跨日界不绕远路；
 * - 雾过渡曲线的距离、浓度、时长逐段插值，非法曲线显式回落内置兜底雾。
 *
 * kill switch：任一季节预设缺失，对应侧取内置兜底帧，不返回空帧、不抛穿透。
 * 确定性：同输入同输出。
 */
class WeatherLayerMixer(
    /** 季节 → 天气帧表；缺省挂内置四季资产，装配侧可注入资产解析结果覆盖。 */
    private val presets: Map<Season, WeatherFrame> = BuiltinSeasonAssets.frames,
) {

    /**
     * 从 [from] 季过渡到 [to] 季，按 [progress]（0..1）混合出一帧天气。
     *
     * progress 越界钳到 0..1；NaN 与无穷按 0 处理。
     */
    fun mix(from: Season, to: Season, progress: Float): WeatherFrame {
        val p = when {
            progress.isNaN() -> 0.0
            progress.isInfinite() -> 0.0
            else -> progress.coerceIn(0f, 1f).toDouble()
        }
        // 预设缺失显式回落内置兜底帧，不留空。
        val f = presets[from] ?: WeatherFrame.FALLBACK
        val t = presets[to] ?: WeatherFrame.FALLBACK

        val discreteKey = if (p < 0.5) f.skyboxKey else t.skyboxKey
        val waterKey = if (p < 0.5) f.waterMaterialKey else t.waterMaterialKey
        val tint = SeasonFogTransition.lerpArgb(f.skyTintArgb, t.skyTintArgb, p)
        val sun = shortestArc(f.sunAngleDeg, t.sunAngleDeg, p)
        val fog = mixFog(f.fog, t.fog, p)

        return WeatherFrame(
            skyboxKey = discreteKey,
            skyTintArgb = tint,
            sunAngleDeg = sun,
            fog = fog,
            waterMaterialKey = waterKey,
        )
    }

    private fun mixFog(
        from: SeasonFogTransition,
        to: SeasonFogTransition,
        p: Double,
    ): SeasonFogTransition {
        val start = lerp(from.fogStart, to.fogStart, p)
        val end = lerp(from.fogEnd, to.fogEnd, p)
        if (end <= start) return SeasonFogTransition.FALLBACK
        val color = SeasonFogTransition.lerpArgb(from.fogColorArgb, to.fogColorArgb, p)
        val initial = lerp(from.initialFog, to.initialFog, p).coerceIn(0.0, 1.0)
        val mid = lerp(from.intermediateDurationMs.toDouble(), to.intermediateDurationMs.toDouble(), p)
            .roundToLong().coerceAtLeast(0L)
        val maxT = lerp(from.maxDurationMs.toDouble(), to.maxDurationMs.toDouble(), p)
            .roundToLong().coerceAtLeast(0L)
        if (maxT <= mid) return SeasonFogTransition.FALLBACK
        return SeasonFogTransition(
            fogStart = start,
            fogEnd = end,
            fogColorArgb = color,
            initialFog = initial,
            intermediateDurationMs = mid,
            maxDurationMs = maxT,
        )
    }

    private fun lerp(a: Double, b: Double, t: Double): Double = a + (b - a) * t

    companion object {
        /**
         * 太阳角度最短弧插值。
         *
         * 口径：角度按 0..360 方位角处理，取两角度之间的劣弧，差值归一到 -180..180；
         * 跨 360 日界（如 350 度 → 10 度）走 20 度近路而不是 340 度远路。
         * 若装配侧把太阳角度当仰角（0..180）使用，由装配侧钳到合法区间，本函数不裁切。
         */
        fun shortestArc(from: Double, to: Double, t: Double): Double {
            val k = t.coerceIn(0.0, 1.0)
            val delta = ((to - from + 540.0) % 360.0) - 180.0
            val raw = from + delta * k
            return ((raw % 360.0) + 360.0) % 360.0
        }
    }
}
