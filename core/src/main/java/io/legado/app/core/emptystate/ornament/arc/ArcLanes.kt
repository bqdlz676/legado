package io.legado.app.core.emptystate.ornament.arc

/**
 * 绢纹弧多道排布：道数随半径递增但有上限；道间距随所在半径与道序递增，
 * 外道比内道更疏，避免多道弧挤成一根粗线。
 */
object ArcLanes {

    /** 弧道数上限，超出不再加道，免得外圈一圈密纹。 */
    const val MAX_LANES: Int = 6

    /** 由半径定道数：半径越大道数越多；半径 ≤0 兜底 1 道，不返 0 道。 */
    fun laneCount(radius: Int): Int {
        val r = radius.coerceAtLeast(1)
        return (r / 60 + 1).coerceAtMost(MAX_LANES).coerceAtLeast(1)
    }

    /** 第 [lane] 道（0 起始）与相邻内道的间距；间距随半径与道序递增。 */
    fun gapAt(lane: Int, baseRadius: Int): Int {
        val r = baseRadius.coerceAtLeast(1)
        val k = lane.coerceAtLeast(0)
        return 8 + r / 32 + k * 4
    }

    /** 排出同心弧道表：角度沿用 [startDeg] [endDeg]，半径自基础半径逐道外扩。 */
    fun plan(cx: Int, cy: Int, baseRadius: Int, startDeg: Int, endDeg: Int): List<SilkArc> {
        val lanes = laneCount(baseRadius)
        return List(lanes) { lane ->
            SilkArc.create(
                cx = cx,
                cy = cy,
                radius = baseRadius + cumulativeGap(lane, baseRadius),
                startDeg = startDeg,
                endDeg = endDeg,
            )
        }
    }

    /** 第 [lane] 道之前各道间距累计外扩量。 */
    private fun cumulativeGap(lane: Int, baseRadius: Int): Int {
        var total = 0
        for (k in 0 until lane) total += gapAt(k, baseRadius)
        return total
    }
}
