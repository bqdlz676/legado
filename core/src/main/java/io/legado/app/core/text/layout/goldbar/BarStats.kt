package io.legado.app.core.text.layout.goldbar

import kotlin.math.abs

/**
 * 滚动条统计：五类标记次数、滑块长度、滑块占比、吸附命中数、最大回弹量。
 * 只读快照；空样本给全零，不拿空除。
 */
data class BarStats(
    val invalidCount: Int,
    val hiddenCount: Int,
    val clampedCount: Int,
    val overrunCount: Int,
    val freeCount: Int,
    val thumbLenPx: Double,
    val thumbRatio: Double,
    val snapHits: Int,
    val maxOvershootPx: Double,
) {

    companion object {

        /**
         * 汇总一层滚动条会话内的几何、位置、磁吸、回弹样本。
         *
         * @param geometries 轨道几何样本。
         * @param positions 滑块位置样本。
         * @param snaps 磁吸结果样本。
         * @param overshoots 回弹结果样本；最大回弹量按绝对值取。
         */
        fun summarize(
            geometries: List<BarGeometry>,
            positions: List<ThumbPosition>,
            snaps: List<SnapResult>,
            overshoots: List<OverscrollResult>,
        ): BarStats {
            val invalid = geometries.count { it.invalid }
            val hidden = geometries.count { it.hidden }
            val clamped = positions.count { it.clamped } +
                snaps.count { it.clamped } +
                overshoots.count { it.clamped }
            val overrun = positions.count { it.overrun }
            val free = snaps.count { it.free }

            val sample = geometries.firstOrNull { !it.invalid && !it.hidden }
            val thumbLen = sample?.thumbLenPx ?: 0.0
            val ratio = when {
                sample == null || sample.contentLenPx <= 0.0 -> 0.0
                else -> sample.viewportLenPx / sample.contentLenPx
            }

            val snapHits = snaps.count { !it.free }
            val maxOvershoot = overshoots.maxOfOrNull { abs(it.overshootPx) } ?: 0.0

            return BarStats(
                invalidCount = invalid,
                hiddenCount = hidden,
                clampedCount = clamped,
                overrunCount = overrun,
                freeCount = free,
                thumbLenPx = thumbLen,
                thumbRatio = ratio,
                snapHits = snapHits,
                maxOvershootPx = maxOvershoot,
            )
        }
    }
}

