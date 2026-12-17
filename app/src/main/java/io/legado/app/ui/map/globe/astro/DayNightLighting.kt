package io.legado.app.ui.map.globe.astro

import io.legado.app.ui.map.globe.GlobeConfig
import io.legado.app.ui.map.globe.geo.Geo
import kotlin.math.cos

/**
 * 昼夜 / 晨昏线纯光照数学（切片 19：暗半球 ×0.15 偏蓝；晨昏线 5° 渐变带）。
 *
 * 只吃「法线 · 太阳方向」余弦标量，不碰向量与 Android 类型，JVM 单测可直断；
 * 与 [Sun] 的向量口径同源：余弦 >0 朝向太阳，<0 背向，0 即晨昏线。
 */
object DayNightLighting {

    /** 晨昏带半宽余弦：5° 两侧线性过渡（cos 5°）。 */
    private val bandCos: Double = cos(GlobeConfig.TERMINATOR_BAND_DEG * Geo.DEG2RAD)

    /**
     * 日照系数 0（夜）→ 1（昼）。
     * 余弦 ≥ cos5° 全昼，≤ −cos5° 全夜，带内线性过渡；带外钳制，不做硬切。
     */
    fun terminatorBlend(cosZenith: Double): Float {
        val d = cosZenith.coerceIn(-1.0, 1.0)
        if (d >= bandCos) return 1f
        if (d <= -bandCos) return 0f
        return ((d + bandCos) / (2.0 * bandCos)).toFloat().coerceIn(0f, 1f)
    }

    /**
     * 暗半球亮度系数：夜侧 ×[GlobeConfig.NIGHT_BRIGHTNESS]（0.15），昼侧 1，
     * 晨昏带内按日照系数线性过渡。
     */
    fun nightDimFactor(cosZenith: Double): Float {
        val day = terminatorBlend(cosZenith)
        return GlobeConfig.NIGHT_BRIGHTNESS + (1f - GlobeConfig.NIGHT_BRIGHTNESS) * day
    }

    /**
     * 冷蓝偏移倍率（RGB）：夜侧 R/G 下压更多、B 相对保留，整体往冷蓝偏；昼侧全 1。
     * 与 [nightDimFactor] 的亮度倍率叠加使用；返回顺序 (r, g, b)。
     */
    fun nightTint(cosZenith: Double): Triple<Float, Float, Float> {
        val night = 1f - terminatorBlend(cosZenith)
        val r = (1f - night * (1f - 0.72f)).coerceIn(0f, 1f)
        val g = (1f - night * (1f - 0.82f)).coerceIn(0f, 1f)
        val b = (1f - night * (1f - 1.05f)).coerceIn(0f, 1f)
        return Triple(r, g, b)
    }
}
