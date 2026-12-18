package io.legado.app.ui.map.hud

import kotlin.math.cos
import kotlin.math.roundToLong
import kotlin.math.toRadians

/**
 * 比例尺纯 JVM 换算核心（MAP-HUD-01）：缩放档 + 纬度 + 屏幕密度 + 可视宽 → 条长 / 整刻度 / 文案。
 *
 * 〔为什么独立成核〕HUD 层不参与 3D 帧预算，比例尺换算必须是不读渲染帧、不持渲染句柄的纯函数；
 * 壳层只按结果快照渲染，换算口径改坏即由单测拦下。
 *
 * 〔换算口径〕赤道 Web Mercator 地面分辨率，与 planar 包 MercatorTilePipeline 委托的 mercscale
 * 宿主同基数：赤道每像素米数 = 地球赤道周长 / 世界宽（256 左移缩放档），再按 96dpi 基准密度折算；
 * 纬度修正乘 cos(纬度弧度)；整刻度取 1-2-5 系列中与目标条长对应米数最接近的一档，并列取较小档。
 *
 * 〔适用条件〕缩放档 0..20，纬度 -90..90 度，dpi 与可视宽为正整数；非法输入落
 * [ScaleBarView.Invalid]，HUD 按 kill switch 隐藏，不遮地图。
 */
object ScaleBarMeasure {

    /** 换算结果四态之两态：成功快照 / 非法输入；空帧与退化态由壳层显隐口径兜底，不在本核造态。 */
    sealed interface ScaleBarView {

        /**
         * 换算成功。
         *
         * @param barPx 比例尺条长（px），零与负值不会出现在此态
         * @param stepMeters 整刻度对应的地面米数（1-2-5 系列）
         * @param labelText 条下文案（米 / 千米口径）
         * @param metersPerPixel 每像素代表的地面米数（含纬度修正）
         */
        data class Ready(
            val barPx: Long,
            val stepMeters: Int,
            val labelText: String,
            val metersPerPixel: Double,
        ) : ScaleBarView

        /** 非法输入：缩放档越界 / 纬度越界 / 密度或可视宽非正 / 非数值；HUD 隐藏不遮地图。 */
        data class Invalid(val reasonKey: String) : ScaleBarView
    }

    /**
     * 比例尺换算入口（纯函数，无时钟、无平台依赖）。
     *
     * @param zoom 缩放档，合法域 [0, 20]
     * @param latDeg 中心纬度（度），合法域 [-90, 90]
     * @param dpi 屏幕每英寸点数，必须 >0
     * @param viewWidthPx 可视宽度 px，必须 >0
     */
    fun measure(zoom: Int, latDeg: Double, dpi: Int, viewWidthPx: Int): ScaleBarView {
        if (zoom !in MIN_ZOOM..MAX_ZOOM) return ScaleBarView.Invalid(KEY_ZOOM)
        if (!latDeg.isFinite() || latDeg < MIN_LAT_DEG || latDeg > MAX_LAT_DEG) {
            return ScaleBarView.Invalid(KEY_LAT)
        }
        if (dpi <= 0) return ScaleBarView.Invalid(KEY_DPI)
        if (viewWidthPx <= 0) return ScaleBarView.Invalid(KEY_WIDTH)

        val worldPx = BASE_TILE_PX.toLong() shl zoom
        val equatorialMpp = EARTH_CIRCUM_M / worldPx
        val latFactor = cos(latDeg.toRadians()).coerceIn(0.0, 1.0)
        // 极点附近墨卡托投影退化（纬度因子趋近零），条长会溢出失真：按非法输入隐藏，不硬画。
        if (latFactor <= POLE_FACTOR_EPSILON) return ScaleBarView.Invalid(KEY_LAT)
        val metersPerPixel = equatorialMpp * BASELINE_DPI / dpi * latFactor
        if (!metersPerPixel.isFinite() || metersPerPixel <= 0.0) {
            return ScaleBarView.Invalid(KEY_MPP)
        }

        val targetBarPx = viewWidthPx / BAR_FRACTION_DENOMINATOR
        val targetMeters = metersPerPixel * targetBarPx
        val stepMeters = nearestNiceStep(targetMeters)
        val barPx = (stepMeters / metersPerPixel).roundToLong()
        if (barPx <= 0L) return ScaleBarView.Invalid(KEY_BAR_PX)

        return ScaleBarView.Ready(
            barPx = barPx,
            stepMeters = stepMeters,
            labelText = formatLabel(stepMeters),
            metersPerPixel = metersPerPixel,
        )
    }

    /** 1-2-5 整刻度系列：与目标米数差最小者胜出，并列取较小档（条不偏长，读数更稳）。 */
    private fun nearestNiceStep(targetMeters: Double): Int {
        var best = NICE_CANDIDATES[0]
        var bestDiff = absDiff(best, targetMeters)
        for (candidate in NICE_CANDIDATES) {
            val diff = absDiff(candidate, targetMeters)
            if (diff < bestDiff) {
                best = candidate
                bestDiff = diff
            }
        }
        return best
    }

    private fun absDiff(candidate: Int, target: Double): Double {
        val d = candidate.toDouble() - target
        return if (d < 0.0) -d else d
    }

    /** 文案口径：千米以上取整千米，其余取米；1-2-5 系列在千米档必为整千，不造小数。 */
    private fun formatLabel(stepMeters: Int): String = when {
        stepMeters >= 1000 -> "${stepMeters / 1000} km"
        else -> "$stepMeters m"
    }

    private const val MIN_ZOOM = 0
    private const val MAX_ZOOM = 20
    private const val MIN_LAT_DEG = -90.0
    private const val MAX_LAT_DEG = 90.0
    private const val BASE_TILE_PX = 256
    private const val BASELINE_DPI = 96
    private const val BAR_FRACTION_DENOMINATOR = 4

    /** 极点退化阈值：纬度因子低于此值视为投影不可用，隐藏比例尺。 */
    private const val POLE_FACTOR_EPSILON = 1.0e-6

    /** 地球赤道周长（米）：WGS84 赤道周长 40075016 米，与 mercscale 宿主同基数。 */
    private const val EARTH_CIRCUM_M = 40_075_016.0

    /** 1-2-5 系列：1m 起至 5000km，覆盖缩放档 0..20 的地面跨度。 */
    private val NICE_CANDIDATES: IntArray = intArrayOf(
        1, 2, 5,
        10, 20, 50,
        100, 200, 500,
        1_000, 2_000, 5_000,
        10_000, 20_000, 50_000,
        100_000, 200_000, 500_000,
        1_000_000, 2_000_000, 5_000_000,
    )

    const val KEY_ZOOM = "hud.scale.zoom_out_of_range"
    const val KEY_LAT = "hud.scale.lat_out_of_range"
    const val KEY_DPI = "hud.scale.dpi_non_positive"
    const val KEY_WIDTH = "hud.scale.width_non_positive"
    const val KEY_MPP = "hud.scale.mpp_non_positive"
    const val KEY_BAR_PX = "hud.scale.bar_zero_pixel"
}
