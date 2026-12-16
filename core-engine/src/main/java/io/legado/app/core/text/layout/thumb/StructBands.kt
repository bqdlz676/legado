package io.legado.app.core.text.layout.thumb

import kotlin.math.floor

/** 结构条带类型：标题 / 正文 / 留白。 */
enum class BandKind { HEADING, BODY, BLANK }

/**
 * 页面结构块：[kind] 定视觉归属，[sourceHeightPx] 为源页内该块所占高度（px），
 * 用作比例权重；纯数据，不绑渲染对象。
 */
data class LayoutBlock(val kind: BandKind, val sourceHeightPx: Int)

/**
 * 一条横条带：[kind] 类型，[heightPx] 占目标高的整数像素；[merged] 表示
 * 它由窄页高下吞并了更小的条带。
 */
data class Band(
    val kind: BandKind,
    val heightPx: Int,
    val merged: Boolean,
)

/**
 * 条带压缩回执：[bands] 自上而下；[empty] 为页结构为空或目标高非正；
 * [merged] 表示发生过最小带合并。
 */
data class BandsResult(
    val bands: List<Band>,
    val empty: Boolean,
    val merged: Boolean,
)

/** 页面结构压条带：按源高比例取整分配目标高，带数超限时吞并最小带。 */
object StructBands {

    /**
     * 把页面结构压成横条带：各带高按源高比例向下取整，取整余量整笔并入末带；
     * 带数多于目标高时，反复吞并最小带直到带数 ≤ 目标高。
     *
     * 〔为什么余量归末带〕逐带取整丢掉的零头若摊回各带会反复改高度；整笔归末带后
     * 条带总高恒等于目标高，不留一像素白线，上层按带高叠色时也不会漏缝。
     *
     * @param pageLayout 自上而下的结构块；空表判 [BandsResult.empty]。
     * @param targetH 目标高（px）；≤0 判 [BandsResult.empty]。
     */
    fun bands(pageLayout: List<LayoutBlock>, targetH: Int): BandsResult {
        if (pageLayout.isEmpty() || targetH <= 0) {
            return BandsResult(bands = emptyList(), empty = true, merged = false)
        }
        val total = pageLayout.sumOf { it.sourceHeightPx }.coerceAtLeast(1)
        val weights = pageLayout.map { it.sourceHeightPx.coerceAtLeast(0) }
        val heights = weights.map { w -> floor(w.toDouble() * targetH / total).toInt() }.toMutableList()
        // 比例取整后丢的零头整笔并入末带。
        heights[heights.lastIndex] += targetH - heights.sum()

        val working = pageLayout.mapIndexed { i, block ->
            Band(block.kind, heights[i], merged = false)
        }.toMutableList()

        var mergedFlag = false
        while (working.size > targetH) {
            val victim = working.indexOfMinHeight()
            // 受害者贴末带时并向前一带，否则并向后一带；幸存者保留邻带类型与合并标记。
            val neighbor = if (victim == working.size - 1) victim - 1 else victim + 1
            val keep = working[neighbor]
            val dead = working[victim]
            working[neighbor] = keep.copy(heightPx = keep.heightPx + dead.heightPx, merged = true)
            working.removeAt(victim)
            mergedFlag = true
        }
        return BandsResult(bands = working.toList(), empty = false, merged = mergedFlag)
    }

    /** 高度最小的条带下标；并列时取靠前一条，次序稳定。 */
    private fun List<Band>.indexOfMinHeight(): Int {
        var best = 0
        var bestH = this[0].heightPx
        for (i in 1 until size) {
            if (this[i].heightPx < bestH) {
                best = i
                bestH = this[i].heightPx
            }
        }
        return best
    }
}
