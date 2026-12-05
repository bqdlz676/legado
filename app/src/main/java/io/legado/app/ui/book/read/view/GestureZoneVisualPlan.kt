package io.legado.app.ui.book.read.view

import io.legado.app.ui.book.read.gesture.Zone
import io.legado.app.ui.book.read.gesture.ZoneConfig

/**
 * FU-301 手势分区命中区视觉排布纯函数（乙-1 阅读页视觉层）。
 *
 * 本件不持 Compose 注解、不触 View；只把视图尺寸与 [ZoneConfig] 换算成五个命中区的
 * 矩形排布 [ZoneRectPlan]，边界口径与宿主纯函数 `zoneOf` 一致：
 *  - 分界线一律归右侧 / 下侧；
 *  - 极窄屏（`w < 3 × sideBand`）中央区优先扩占，左右各保底
 *    [ZoneConfig.sideFloorRatio]（默认 15%）宽度，其余划入中央区；
 *  - 角点优先级：左右竖带先于上下横带判定。
 *
 * 命中判定本身仍由 `zoneOf` 负责，本件只做覆盖层矩形排布，不重复实现判定。
 */

/**
 * 单个命中区矩形排布决策（不可变，坐标相对视图左 / 上缘，单位 px）。
 *
 * @param zone 手势分区
 * @param left 左缘 x（含）
 * @param top 上缘 y（含）
 * @param right 右缘 x（不含）
 * @param bottom 下缘 y（不含）
 */
data class ZoneRectPlan(
    val zone: Zone,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

/** 手势分区视觉排布计算入口。 */
object GestureZoneVisualPlan {

    /**
     * 是否极窄屏：宽度不足三倍常规竖带宽度时，中央区优先扩占。
     */
    fun isNarrow(w: Float, sideBand: Float): Boolean = w < 3f * sideBand

    /**
     * 左右竖带宽度（px）。常规屏各取 [ZoneConfig.sideBand]；极窄屏按保底比例折算，
     * 比例钳制在 0f..0.5f，避免竖带吞并中央区。
     */
    fun sideBands(w: Float, config: ZoneConfig): Pair<Float, Float> {
        if (!w.isFinite() || w <= 0f) return 0f to 0f
        return if (isNarrow(w, config.sideBand)) {
            val floor = config.sideFloorRatio.coerceIn(0f, 0.5f)
            val band = w * floor
            band to band
        } else {
            config.sideBand to config.sideBand
        }
    }

    /**
     * 推导五个命中区矩形。尺寸退化或坐标非有限时返回空列表，由视觉层回退整屏中央区，
     * 不抛异常。
     */
    fun layoutZones(w: Float, h: Float, config: ZoneConfig): List<ZoneRectPlan> {
        if (w <= 0f || h <= 0f) return emptyList()
        if (!w.isFinite() || !h.isFinite()) return emptyList()

        val (leftBand, rightBand) = sideBands(w, config)
        val topBand = config.topBand.coerceAtLeast(0f)
        val bottomBand = config.bottomBand.coerceAtLeast(0f)
        val innerLeft = leftBand
        val innerRight = w - rightBand
        val innerTop = topBand
        val innerBottom = h - bottomBand

        return listOf(
            ZoneRectPlan(Zone.LEFT, 0f, 0f, leftBand, h),
            ZoneRectPlan(Zone.RIGHT, innerRight, 0f, w, h),
            ZoneRectPlan(Zone.TOP, innerLeft, 0f, innerRight, topBand),
            ZoneRectPlan(Zone.BOTTOM, innerLeft, innerBottom, innerRight, h),
            ZoneRectPlan(Zone.CENTER, innerLeft, innerTop, innerRight, innerBottom)
        )
    }

    /**
     * 取指定分区的矩形；不存在（退化尺寸）时返回 null。
     */
    fun rectOf(zone: Zone, w: Float, h: Float, config: ZoneConfig): ZoneRectPlan? =
        layoutZones(w, h, config).firstOrNull { it.zone == zone }
}
