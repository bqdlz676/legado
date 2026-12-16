package io.legado.app.core.text.layout.hairline

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 一个交点：横竖线共用的像素坐标。
 *
 * @property xPx 竖线对齐后的像素列（交汇双方共享同一值）。
 * @property yPx 横线对齐后的像素行（交汇双方共享同一值）。
 * @property verticalIndex 参与交汇的竖线原始序号。
 * @property horizontalIndex 参与交汇的横线原始序号。
 */
data class Joint(
    val xPx: Float,
    val yPx: Float,
    val verticalIndex: Int,
    val horizontalIndex: Int,
)

/**
 * 交点吸附回执：共享像素坐标的交点列 + 散列 / 重合去重 / 容差钳制留痕。
 *
 * @property joints 交点列；横竖线在每个交点共用同一吸附坐标，避免拐角出现 1px 缺口。
 * @property looseVerticalIndices 无法与共享坐标对齐（偏差超容差）的竖线序号。
 * @property looseHorizontalIndices 无法与共享坐标对齐（偏差超容差）的横线序号。
 * @property clamped 容差非法被钳到默认值时为真。
 * @property loose 存在无法对齐的线时为真。
 * @property dedup 重合线吸附到同一坐标、只保留一条时为真。
 */
data class JoinResult(
    val joints: List<Joint>,
    val looseVerticalIndices: List<Int>,
    val looseHorizontalIndices: List<Int>,
    val clamped: Boolean,
    val loose: Boolean,
    val dedup: Boolean,
) {
    companion object {
        /** 默认交汇容差（px）：同一条框边上坐标偏差在此内视为同一条线。 */
        const val DEFAULT_TOLERANCE_PX: Float = 1f

        /**
         * 把竖线 x 列与横线 y 行吸附到共享像素坐标，出交点列。
         *
         * - 容差 ≤0 / 非有限钳到 [DEFAULT_TOLERANCE_PX] 并标 [clamped]；
         * - 线位偏离共享像素坐标超过容差 → 记 [loose]，进散列序号；
         * - 重合线（吸附到同一坐标）只保留一条，标 [dedup]；
         * - 一侧为空时，另一侧的线没有交汇对象，整侧记 loose。
         */
        fun join(
            verticals: List<Float>,
            horizontals: List<Float>,
            tolerance: Float,
        ): JoinResult {
            val tolBad = !tolerance.isFinite() || tolerance <= 0f
            val tol = if (tolBad) DEFAULT_TOLERANCE_PX else tolerance

            val vClusters = clusterAxis(verticals, tol)
            val hClusters = clusterAxis(horizontals, tol)

            val joints = buildList {
                for (vc in vClusters) {
                    for (hc in hClusters) {
                        add(Joint(vc.coordinate, hc.coordinate, vc.members.first(), hc.members.first()))
                    }
                }
            }

            val looseV = when {
                horizontals.isEmpty() -> verticals.indices.toList()
                else -> vClusters.flatMap { it.loose }
            }
            val looseH = when {
                verticals.isEmpty() -> horizontals.indices.toList()
                else -> hClusters.flatMap { it.loose }
            }
            val dedup = vClusters.any { it.members.size > 1 } ||
                hClusters.any { it.members.size > 1 }

            return JoinResult(
                joints = joints,
                looseVerticalIndices = looseV,
                looseHorizontalIndices = looseH,
                clamped = tolBad,
                loose = looseV.isNotEmpty() || looseH.isNotEmpty(),
                dedup = dedup,
            )
        }

        /** 单轴聚类：按吸附像素坐标分组；组内偏差超容差的原始线记 loose。 */
        private fun clusterAxis(lines: List<Float>, tol: Float): List<AxisCluster> {
            if (lines.isEmpty()) return emptyList()
            val snapped = lines.mapIndexed { i, value ->
                val coord = if (value.isFinite()) value.roundToInt().toFloat() else 0f
                i to coord
            }
            return snapped.groupBy { it.second }.map { (coord, entries) ->
                val members = entries.map { it.first }
                val loose = entries
                    .filter { abs(lines[it.first] - coord) > tol }
                    .map { it.first }
                AxisCluster(coord, members, loose)
            }
        }
    }
}

/** 单轴吸附簇：多条原始线吸附到同一像素坐标时合并为一簇，去重后对外只出一条。 */
private data class AxisCluster(
    val coordinate: Float,
    val members: List<Int>,
    val loose: List<Int>,
)
