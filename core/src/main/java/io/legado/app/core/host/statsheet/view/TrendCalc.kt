package io.legado.app.core.host.statsheet.view

/**
 * 趋势方向：相对上期上升 / 下降 / 持平。
 */
enum class TrendDirection { UP, DOWN, FLAT }

/**
 * 环比趋势计算：当前期对上期的百分比变化与方向。
 *
 * 兜底口径：上期为 0 时不做除法，百分比兜底 0.0；方向仍按差值判定
 * （当前 > 上期为 UP，< 为 DOWN，相等为 FLAT），避免除零崩溃也避免方向丢失。
 *
 * 纯度：纯数值推导，不读钟、不碰 IO。
 */
object TrendCalc {

    /** 趋势结果：变化百分比（百分点口径，如 50.0 表示增长 50%）+ 方向。 */
    data class Trend(val percent: Double, val direction: TrendDirection)

    /**
     * 计算 [current] 相对 [previous] 的环比趋势。
     */
    fun trend(current: Long, previous: Long): Trend {
        val direction = when {
            current > previous -> TrendDirection.UP
            current < previous -> TrendDirection.DOWN
            else -> TrendDirection.FLAT
        }
        if (previous == 0L) return Trend(0.0, direction)
        val percent = (current - previous).toDouble() / previous * 100.0
        return Trend(percent, direction)
    }
}
