package io.legado.app.core.compute

import kotlin.math.floor
import kotlin.math.max

/**
 * 容器布局预算（纯函数内核，零 Android 依赖）。
 *
 * 为什么归 core：栅格列数 / 行数 / 每格尺寸是给定可用宽高、内边距、间隙后的几何计算，
 * 不触碰平台 `View` 与测量过程；视觉侧拿到 [GridPlan] 后再去摆卡片。
 *
 * 〔触控下限〕默认每格不低于 [DEFAULT_TOUCH_TARGET_PX]（48px 触控下限约束）；
 * 容器装不下一个触控块时退化为单列 / 单行兜底，格尺寸可能小于下限，由上层决定隐藏或压缩，
 * 本件不抛异常、不静默放大格尺寸去凑列数。
 *
 * 〔单位口径〕全部 px；dp→px 换算归接线层。
 */
object GridLayoutBudget {

    /** Material 触控建议下限 48px；任务书要求的 48dp 下限由接线层换算后传入。 */
    const val DEFAULT_TOUCH_TARGET_PX: Float = 48f

    /**
     * 计算栅格方案。
     *
     * @param bounds 容器宽高与内边距（四周同值内边距）。
     * @param gapPx 格间距（px）；负值按 0 兜底。
     * @param minTouchPx 单格触控下限（px）；非正值回退 [DEFAULT_TOUCH_TARGET_PX]。
     * @return 列数、行数、每格宽高、实际间隙；列 / 行数至少为 1，非法维度格尺寸兜底 0。
     */
    fun plan(
        bounds: GridBounds,
        gapPx: Float,
        minTouchPx: Float = DEFAULT_TOUCH_TARGET_PX,
    ): GridPlan {
        val gap = gapPx.coerceAtLeast(0f)
        val touch = if (minTouchPx > 0f) minTouchPx else DEFAULT_TOUCH_TARGET_PX
        val pad = bounds.paddingPx.coerceAtLeast(0f)
        val usableW = (bounds.widthPx - 2 * pad).coerceAtLeast(0f)
        val usableH = (bounds.heightPx - 2 * pad).coerceAtLeast(0f)

        val columns = axisCount(usableW, gap, touch)
        val rows = axisCount(usableH, gap, touch)

        val cellWidth = if (columns > 0) {
            (usableW - gap * (columns - 1)) / columns
        } else {
            0f
        }
        val cellHeight = if (rows > 0) {
            (usableH - gap * (rows - 1)) / rows
        } else {
            0f
        }
        return GridPlan(
            columns = columns,
            rows = rows,
            cellWidthPx = cellWidth.coerceAtLeast(0f),
            cellHeightPx = cellHeight.coerceAtLeast(0f),
            gapPx = gap,
        )
    }

    /**
     * 单轴可排数量：n 个格子满足 `usable - gap*(n-1) ≥ n*touch`，
     * 化简 `n ≤ (usable + gap) / (touch + gap)`；装不下时兜底 1 格。
     */
    private fun axisCount(usable: Float, gap: Float, touch: Float): Int {
        if (usable <= 0f) return 1
        val byTouch = floor((usable + gap) / (touch + gap)).toInt()
        return max(1, byTouch)
    }
}

/** 容器几何边界（不可变；宽高为外框尺寸，内边距四周同值）。 */
data class GridBounds(
    val widthPx: Float,
    val heightPx: Float,
    val paddingPx: Float,
)

/**
 * 栅格方案（不可变）。
 *
 * @param columns 列数（≥1）。
 * @param rows 行数（≥1）。
 * @param cellWidthPx 每格宽（px）；容器非法时兜底 0。
 * @param cellHeightPx 每格高（px）；容器非法时兜底 0。
 * @param gapPx 格间距（px）。
 */
data class GridPlan(
    val columns: Int,
    val rows: Int,
    val cellWidthPx: Float,
    val cellHeightPx: Float,
    val gapPx: Float,
)
