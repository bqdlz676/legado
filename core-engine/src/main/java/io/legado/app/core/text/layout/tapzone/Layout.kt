package io.legado.app.core.text.layout.tapzone

import kotlin.math.floor

/**
 * 页面三区切分：左 PREV / 中 MENU / 右 NEXT，横排按水平比例切三条竖带，纵向铺满版心。
 *
 * 〔为什么只切水平条〕阅读器点击意图分区历来按左中右横带约定；上下边留给状态栏与
 * 工具条，本层不切竖条。竖排方向映射留待对应排版单另接。
 */
object Layout {

    /** 两侧边带各占页宽的默认比例；输入越界时回落此值。 */
    const val DEFAULT_SPLIT_RATIO: Float = 0.3f

    /** 比例下界：≤0 时侧边带收窄为零，无命中意义。 */
    private const val MIN_SPLIT_RATIO: Float = 0.0f

    /** 比例上界：≥0.5 时两条侧边合计吃掉中间，中区宽为零。 */
    private const val MAX_SPLIT_RATIO: Float = 0.5f

    /**
     * 切分结果。
     *
     * @param zones 最终保留（宽 >0）的触点区；退化窄带已剔除并记入 [tooNarrow]。
     * @param assumed 比例输入越界、回落默认 0.3 时为 true。
     * @param tooNarrow 宽 ≤0 被丢弃的区意图；配置回放可据此发现页宽过窄或比例失调。
     * @param splitRatio 实际采用的比例（回落时为默认值）。
     */
    data class LayoutResult(
        val pageW: Float,
        val pageH: Float,
        val zones: List<Zone>,
        val assumed: Boolean,
        val tooNarrow: List<TapIntent>,
        val splitRatio: Float,
    )

    /**
     * @param pageW 版心宽（像素）；@param pageH 版心高（像素）。
     * @param splitRatio 两侧边带各占页宽比例；≤0 或 ≥0.5 判 invalid 回落默认 0.3。
     */
    fun layout(pageW: Float, pageH: Float, splitRatio: Float): LayoutResult {
        val ratio: Float
        val assumed: Boolean
        if (splitRatio <= MIN_SPLIT_RATIO || splitRatio >= MAX_SPLIT_RATIO) {
            // ≤0 侧边带无宽；≥0.5 两条侧边合计吃掉中间。两种都不合法，回落 0.3 兜底。
            ratio = DEFAULT_SPLIT_RATIO
            assumed = true
        } else {
            ratio = splitRatio
            assumed = false
        }

        val w = pageW.toInt().coerceAtLeast(0)
        val h = pageH.toInt().coerceAtLeast(0)
        val sideBand = floor(w * ratio).toInt()
        val leftRight = sideBand
        val rightLeft = w - sideBand

        val tooNarrow = mutableListOf<TapIntent>()
        val kept = mutableListOf<Zone>()

        // 逐带判定窄带；丢弃条带并入相邻保留带，保证剩余区仍完整铺满页面。
        val prevKept = leftRight > 0
        val menuKept = rightLeft - leftRight > 0
        val nextKept = w - rightLeft > 0

        for ((intent, l, r) in sequenceOf(
            Triple(TapIntent.PREV, 0, leftRight),
            Triple(TapIntent.MENU, leftRight, rightLeft),
            Triple(TapIntent.NEXT, rightLeft, w),
        )) {
            val keptBand = when (intent) {
                TapIntent.PREV -> prevKept
                TapIntent.MENU -> menuKept
                TapIntent.NEXT -> nextKept
                TapIntent.NONE -> false
            }
            if (!keptBand) {
                tooNarrow += intent
                continue
            }
            // 邻带被丢弃时把其条带并入本带：左带丢则中区左沿归零，右带丢则中区右沿贴版心。
            val finalL = when {
                intent == TapIntent.MENU && !prevKept -> 0
                else -> l
            }
            val finalR = when {
                intent == TapIntent.MENU && !nextKept -> w
                intent == TapIntent.PREV && !menuKept -> w
                else -> r
            }
            kept += Zone(finalL.toFloat(), 0f, finalR.toFloat(), h.toFloat(), intent)
        }

        assertTiling(kept, w)
        return LayoutResult(
            pageW = pageW,
            pageH = pageH,
            zones = kept,
            assumed = assumed,
            tooNarrow = tooNarrow,
            splitRatio = ratio,
        )
    }

    /**
     * 铺断言：保留区按左沿排序后首尾相接、不留缝、不重叠，且并集恰为整页宽。
     *
     * 〔为什么断言写在内核〕切分留缝会让点缝里的点击无响应（像卡死），重叠会让
     * 同一点翻错方向；这两条是分区配错的硬伤，不能静默带病出页。
     */
    private fun assertTiling(zones: List<Zone>, pageW: Int) {
        require(zones.isNotEmpty() || pageW == 0) { "版心宽为正时至少须保留一个触点区" }
        val sorted = zones.sortedBy { it.left }
        var cursor = 0
        for (zone in sorted) {
            val l = zone.left.toInt()
            val r = zone.right.toInt()
            require(l >= cursor) { "触点区重叠：${zone.intent} 左沿 $l 小于已铺右沿 $cursor" }
            require(l == cursor) { "切分留缝：$cursor 到 $l 之间无区覆盖" }
            require(r > l) { "出现非宽触点区：${zone.intent} [$l, $r]" }
            cursor = r
        }
        require(cursor == pageW) { "三区并集未铺满页面：铺到 $cursor，版心宽 $pageW" }
    }
}
