package io.legado.app.core.emptystate.ornament.arc

/** 一段被保留（或被留白）的弧，角度闭区间 [startDeg, endDeg]。 */
data class ArcSegment(val startDeg: Int, val endDeg: Int)

/**
 * 弧的断开留白：把弧跨角等分，挑出若干份作缺口；单道缺口不超过弧长三分之一，
 * 剩下的弧段按区间列表返回，渲染层只画保留段。
 */
object ArcBreak {

    /** 缺口占比上限：单道缺口 ≤ 弧长三分之一。 */
    const val MAX_GAP_FRACTION: Float = 1f / 3f

    /** 缺口角度区间表；无缺口或弧长不足等分位时返空表。 */
    fun gaps(arc: SilkArc, gapCount: Int): List<ArcSegment> {
        val span = arc.spanDeg
        val g = gapCount.coerceAtLeast(0)
        if (span <= 0 || g == 0) return emptyList()
        val parts = segmentCount(g)
        val part = span / parts
        if (part <= 0) return emptyList()
        return gapPieceIndices(g, parts).map { piece ->
            val from = arc.startDeg + piece * part
            ArcSegment(from, from + part)
        }
    }

    /** 剔除缺口后保留的弧段；相邻未缺份归并成一段，不留下碎区间。 */
    fun keptSegments(arc: SilkArc, gapCount: Int): List<ArcSegment> {
        val span = arc.spanDeg
        val g = gapCount.coerceAtLeast(0)
        if (span <= 0) return emptyList()
        val parts = segmentCount(g)
        val part = span / parts
        if (part <= 0) return listOf(ArcSegment(arc.startDeg, arc.startDeg + span))
        val gapPieces = gapPieceIndices(g, parts).toSet()
        val kept = BooleanArray(parts) { it !in gapPieces }

        val result = mutableListOf<ArcSegment>()
        var i = 0
        while (i < parts) {
            if (!kept[i]) { i++; continue }
            var j = i
            while (j + 1 < parts && kept[j + 1]) j++
            result.add(ArcSegment(arc.startDeg + i * part, arc.startDeg + (j + 1) * part))
            i = j + 1
        }
        return result
    }

    /** 等分份数：缺口 g 道时至少切 3 份，保证每份 ≤ 1/3 弧长。 */
    private fun segmentCount(gapCount: Int): Int = (gapCount + 2).coerceAtLeast(3)

    /** 缺口在等分位上的归属：均匀铺开，首尾份保留不缺。 */
    private fun gapPieceIndices(gapCount: Int, parts: Int): List<Int> {
        val count = gapCount.coerceAtMost(parts - 1)
        if (count <= 0) return emptyList()
        return List(count) { k ->
            ((k + 1) * parts / (count + 1)).coerceIn(1, parts - 1)
        }
    }
}
