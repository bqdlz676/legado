package io.legado.app.core.text.layout.baselinegrid

import kotlin.math.abs

/**
 * 跨页共栅格回执。
 *
 * @property pages 每页行位 y 列表；不足一阶的页为空列表，不抛异常。
 * @property flags 裁决标记集合。
 * @property uneven 相邻页行数差超注入上限时为真。
 */
data class CrossPageResult(
    val pages: List<List<Int>>,
    val flags: Set<Flag>,
    val uneven: Boolean,
) {

    /** 跨页裁决：不足一阶 / 相邻页节律不齐 / 页高列表为空。 */
    enum class Flag { NO_LINE, UNEVEN, EMPTY }
}

/**
 * 让多页共用同一组栅格：每页行位 = 起点 + k × 步长，且不超过该页高。
 *
 * 〔口径〕某页高不足一阶记 [CrossPageResult.Flag.NO_LINE]，仍返空列表而不是抛；
 * 相邻页行位数差超上限记 [CrossPageResult.Flag.UNEVEN]，说明节律在这些页上不一致；
 * 页高列表为空记 [CrossPageResult.Flag.EMPTY]。
 */
object CrossPage {

    /** 相邻页行数差默认上限（行）。 */
    const val DEFAULT_MAX_LINE_GAP: Int = 2

    /**
     * 逐页展开共栅格行位。
     *
     * @param rhythm 共用节律；[pageHeights] 各页版心高（px）；[maxLineGap] 相邻行数差上限。
     */
    fun crossPage(
        rhythm: Rhythm,
        pageHeights: List<Int>,
        maxLineGap: Int = DEFAULT_MAX_LINE_GAP,
    ): CrossPageResult {
        if (pageHeights.isEmpty()) {
            return CrossPageResult(emptyList(), setOf(CrossPageResult.Flag.EMPTY), uneven = false)
        }

        val step = rhythm.step
        val pages = pageHeights.map { height -> linesOn(rhythm.startPx, step, height) }
        val counts = pages.map { it.size }

        val flags = mutableSetOf<CrossPageResult.Flag>()
        if (pages.any { it.isEmpty() }) flags += CrossPageResult.Flag.NO_LINE

        var uneven = false
        for (i in 1 until counts.size) {
            if (abs(counts[i] - counts[i - 1]) > maxLineGap) {
                uneven = true
                flags += CrossPageResult.Flag.UNEVEN
                break
            }
        }

        return CrossPageResult(pages, flags, uneven)
    }

    /** 单页行位：起点起逐线展开，y 不超过页高；放不下一阶返空列表。 */
    private fun linesOn(startPx: Int, step: Int, height: Int): List<Int> {
        if (height < startPx + step) return emptyList()
        val out = mutableListOf<Int>()
        var k = 0
        while (true) {
            val y = startPx + k * step
            if (y > height) break
            out += y
            k++
        }
        return out
    }
}
