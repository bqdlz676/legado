package io.legado.app.core.text.layout.goldbar

import kotlin.math.abs
import kotlin.math.max

/**
 * 章界磁吸：滚动位置落在章偏移吸附窗内时吸到最近章偏移。
 *
 * 〔窗口口径〕窗心为当前 scrollPx、窗半宽 snapWindowPx；距离 ≤ 窗半宽的章偏移入候选，
 * 取绝对差最近者；并列时取先出现的章（靠前偏移）。
 * 〔窗口钳制〕snapWindowPx <0 或非有限钳 0 并标 [SnapResult.clamped]；窗半宽 0 仅正碰章界才吸。
 * 〔落空口径〕窗内无章偏移时原样返回标 [SnapResult.free]，不把连续拖动卡死在章界上。
 * 〔超界回钳〕吸附结果超出可滚上限（maxScrollPx）时钳回 [0, maxScrollPx] 并标 [clamped]；
 * maxScrollPx 缺省为正无穷，即不做内容侧回钳。
 */
object SnapToChapter {

    /**
     * @param scrollPx 当前滚动位置（px）。
     * @param chapterOffsets 章首偏移表（纸带坐标，px）；非有限项跳过。
     * @param snapWindowPx 吸附窗半宽（px）；<0 钳 0。
     * @param maxScrollPx 可滚上限 = contentLenPx − viewportLenPx；用于吸附后超界回钳。
     */
    fun snap(
        scrollPx: Double,
        chapterOffsets: List<Double>,
        snapWindowPx: Double,
        maxScrollPx: Double = Double.POSITIVE_INFINITY,
    ): SnapResult {
        val windowClamped = !snapWindowPx.isFinite() || snapWindowPx < 0.0
        val window = if (windowClamped) 0.0 else snapWindowPx
        val upper = if (maxScrollPx.isFinite()) max(maxScrollPx, 0.0) else Double.POSITIVE_INFINITY

        var nearest: Double? = null
        var nearestDist = Double.POSITIVE_INFINITY
        for (offset in chapterOffsets) {
            if (!offset.isFinite()) continue
            val dist = abs(offset - scrollPx)
            if (dist <= window && dist < nearestDist) {
                nearest = offset
                nearestDist = dist
            }
        }

        if (nearest == null) {
            return SnapResult(scrollPx = scrollPx, free = true, clamped = windowClamped)
        }

        var snapped = nearest
        var clamped = windowClamped
        if (snapped < 0.0 || snapped > upper) {
            snapped = snapped.coerceIn(0.0, upper)
            clamped = true
        }
        return SnapResult(scrollPx = snapped, free = false, clamped = clamped)
    }
}

/**
 * 磁吸结果。
 *
 * @property scrollPx 吸附后（或原样）滚动位置（px）。
 * @property free 窗内无章偏移，未发生吸附。
 * @property clamped 窗宽被钳制，或吸附结果被内容侧回钳。
 */
data class SnapResult(
    val scrollPx: Double,
    val free: Boolean,
    val clamped: Boolean,
)
