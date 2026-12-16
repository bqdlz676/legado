package io.legado.app.core.text.layout.tatter

import kotlin.math.PI

/**
 * 残卷一帧统计：孔数、五类退化留痕次数、安全内框宽高、破损面积估算。
 *
 * 口径：次数由输入回执直接汇总，本类不扫历史；面积为几何估算——孔按圆、撕裂按三角形带、
 * 缺角按直角三角形——只用于密度排序，不做像素级测量。
 */
data class TatterStats(
    val holeCount: Int,
    val invalidCount: Int,
    val clampedCount: Int,
    val flatCount: Int,
    val collapsedCount: Int,
    val relaxedCount: Int,
    val degenerateCount: Int,
    val safeWidthPx: Double,
    val safeHeightPx: Double,
    val damagedAreaPx2: Double,
) {
    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但没残余」。 */
        val Empty: TatterStats = TatterStats(0, 0, 0, 0, 0, 0, 0, 0.0, 0.0, 0.0)

        /**
         * 由规格、孔位场、撕裂边与安全内框对账；不复制列表，只累加计数与面积。
         */
        fun of(
            spec: WearSpec,
            field: HoleFieldResult,
            edges: List<TearEdgeResult>,
            box: SafeBoxResult,
        ): TatterStats {
            val invalid = if (field.invalid) 1 else 0
            val clamped = (if (spec.clamped) 1 else 0) + edges.count { it.clamped }
            val flat = edges.count { it.flat }
            val collapsed = if (box.collapsed) 1 else 0
            val relaxed = if (box.relaxed) 1 else 0
            val degenerate = if (box.degenerate) 1 else 0

            val holeArea = field.holes.sumOf { PI * it.radiusPx * it.radiusPx }
            val tearArea = edges.sumOf { edgeArea(it) }
            val cornerArea = spec.cornerCutPx * spec.cornerCutPx / 2.0

            return TatterStats(
                holeCount = field.holes.size,
                invalidCount = invalid,
                clampedCount = clamped,
                flatCount = flat,
                collapsedCount = collapsed,
                relaxedCount = relaxed,
                degenerateCount = degenerate,
                safeWidthPx = box.box.widthPx,
                safeHeightPx = box.box.heightPx,
                damagedAreaPx2 = holeArea + tearArea + cornerArea,
            )
        }

        /** 撕裂带面积估算：沿边长 × 最大法向侵入 / 2（三角形带口径）。 */
        private fun edgeArea(edge: TearEdgeResult): Double {
            if (edge.points.size < 2) return 0.0
            val depth = edge.points.maxOf { inward(edge.side, it) }
            val length = when (edge.side) {
                TearSide.TOP, TearSide.BOTTOM ->
                    edge.points.last().x - edge.points.first().x
                TearSide.LEFT, TearSide.RIGHT ->
                    edge.points.last().y - edge.points.first().y
            }
            return length.coerceAtLeast(0.0) * depth / 2.0
        }

        private fun inward(side: TearSide, p: EdgePoint): Double = when (side) {
            TearSide.TOP -> p.y
            TearSide.BOTTOM -> -p.y
            TearSide.LEFT -> p.x
            TearSide.RIGHT -> -p.x
        }.coerceAtLeast(0.0)
    }
}
