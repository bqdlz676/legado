package io.legado.app.ui2.reader.gesture

import kotlin.math.abs
import kotlin.math.max

/**
 * 滑动主轴分类：横向翻页、纵向滚动、未达阈值 [None]。
 *
 * 本类只判「往哪条轴滑」，不判方向正负；方向（上/下、左/右）由点按区或上层指针轨迹补充，
 * 避免在纯函数层把方向与轴耦合死，后续接入甩动速度时不必重写分类。
 */
enum class SwipeAxis {

    /** 横向滑动：走翻页链路。 */
    Horizontal,

    /** 纵向滑动：走滚动链路。 */
    Vertical,

    /** 位移未达阈值，不构成滑动。 */
    None;

    companion object {

        /**
         * 取位移绝对值较大者为主轴；两轴位移都小于 [threshold] 时归 [None]。
         *
         * threshold ≤0 视为阈值失效：只要任一轴有位移就分类，纯 (0,0) 仍为 [None]，
         * 防止上层把阈值传成负数后所有手势都被判 None。
         */
        fun classify(dx: Float, dy: Float, threshold: Float): SwipeAxis {
            val adx = abs(dx)
            val ady = abs(dy)
            val dominant = max(adx, ady)
            val effectiveThreshold = threshold.coerceAtLeast(0f)
            if (dominant < effectiveThreshold) return None
            return when {
                adx >= ady -> Horizontal
                else -> Vertical
            }
        }
    }
}
