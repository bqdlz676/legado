package io.legado.app.core.host.bmkgap

/**
 * 拖拽让位几何宿主。
 * 为什么单独算：指示线、空隙撑开、自动滚动三件事必须共用同一个插槽序号，
 * 分开算会让"线在这里、撑开的洞在那里"，用户看到两处对不上。
 * 适用条件：只吃坐标与尺寸，不知道列表项内容。
 */
class BmkgapHost {

    fun resolve(input: BmkgapInput, itemCount: Int): BmkgapResult {
        if (input.itemHeight <= 0 || input.viewportHeight <= 0) {
            return BmkgapResult.Failed(CODE_ILLEGAL_SIZE, KEY_ILLEGAL_SIZE)
        }
        if (input.gap < 0) {
            return BmkgapResult.Failed(CODE_NEGATIVE_GAP, KEY_NEGATIVE_GAP)
        }
        if (itemCount <= 0) {
            return BmkgapResult.Empty(KEY_NO_ITEM)
        }
        val step = input.itemHeight + input.gap
        val contentY = input.fingerY + input.scrollTop
        var index = contentY / step
        if (index < 0) index = 0
        if (index > itemCount) index = itemCount
        val lineY = index * step - input.scrollTop
        val contentHeight = itemCount * step - input.gap
        if (contentHeight <= input.viewportHeight) {
            // 内容不足一屏时仍然给出线位，但标记为 Degraded：此时没有滚动可做，
            // 壳层要按"静态让位"处理，不能等滚动回调，否则动画永远不开始。
            return BmkgapResult.Degraded(index, lineY, KEY_SHORT_CONTENT)
        }
        val openTop = lineY - input.itemHeight
        val openBottom = lineY + input.itemHeight
        val maxLine = input.viewportHeight - input.itemHeight
        var needScroll = false
        var scrollBy = 0
        if (lineY > maxLine) {
            needScroll = true
            scrollBy = lineY - maxLine
        } else if (lineY < input.itemHeight) {
            needScroll = true
            scrollBy = lineY - input.itemHeight
        }
        return BmkgapResult.Ready(
            gapIndex = index,
            lineY = lineY,
            openTop = openTop,
            openBottom = openBottom,
            needScroll = needScroll,
            scrollBy = scrollBy
        )
    }

    /**
     * 边缘热区自动滚动：手指进入距上下边 hotZone 的范围内按比例给滚动量。
     * 比例用整数千分比，避免浮点；maxStep 为满速每帧像素。
     */
    fun edge(
        fingerY: Int,
        viewportHeight: Int,
        hotZone: Int,
        maxStep: Int,
        atTop: Boolean,
        atBottom: Boolean
    ): BmkgapEdge {
        if (viewportHeight <= 0 || hotZone <= 0 || maxStep <= 0) {
            return BmkgapEdge(inHotZone = false, atTop = atTop, atBottom = atBottom, scrollPerFrame = 0)
        }
        val topEdge = fingerY
        val bottomEdge = viewportHeight - fingerY
        return when {
            topEdge < hotZone && !atTop -> {
                val ratio = (hotZone - topEdge) * 1000 / hotZone
                val step = -maxStep * ratio / 1000
                BmkgapEdge(true, atTop, atBottom, if (step == 0) -1 else step)
            }

            bottomEdge < hotZone && !atBottom -> {
                val ratio = (hotZone - bottomEdge) * 1000 / hotZone
                val step = maxStep * ratio / 1000
                BmkgapEdge(true, atTop, atBottom, if (step == 0) 1 else step)
            }

            else -> BmkgapEdge(false, atTop, atBottom, 0)
        }
    }

    /** 插槽序号在拖动结束时的最终落位，供数据层移动使用，口径与 [resolve] 完全一致。 */
    fun finalIndex(input: BmkgapInput, itemCount: Int): Int {
        if (itemCount <= 0) return 0
        val step = if (input.itemHeight + input.gap > 0) input.itemHeight + input.gap else 1
        val contentY = input.fingerY + input.scrollTop
        var index = contentY / step
        if (index < 0) index = 0
        if (index > itemCount) index = itemCount
        return index
    }

    /** 内容总高：末项不带间距，所以减去一个 gap；参数非法给 0，不抛异常。 */
    fun contentHeight(itemCount: Int, itemHeight: Int, gap: Int): Int {
        if (itemCount <= 0 || itemHeight <= 0 || gap < 0) return 0
        return itemCount * (itemHeight + gap) - gap
    }

    companion object {
        const val CODE_ILLEGAL_SIZE = 1
        const val CODE_NEGATIVE_GAP = 2
        const val KEY_ILLEGAL_SIZE = "bmk.gap.illegal_size"
        const val KEY_NEGATIVE_GAP = "bmk.gap.negative_gap"
        const val KEY_NO_ITEM = "bmk.gap.no_item"
        const val KEY_SHORT_CONTENT = "bmk.gap.short_content"
    }
}
