package io.legado.app.core.host.bmkdrag

/**
 * 书签拖拽落位宿主。
 * 为什么把「插入位」与「让位区间」一起算：列表重排动画与数据移动必须用同一口径，
 * 分开算会出现视觉与数据不一致（指示线停在 A，实际落进 B）。
 * 适用条件：纯索引运算，不持有列表内容。
 */
class BmkdragHost {

    fun drop(input: BmkdragInput): BmkdragResult {
        val size = input.size
        if (size < 2) {
            return BmkdragResult.Empty(KEY_TOO_FEW)
        }
        if (input.from < 0 || input.from >= size) {
            return BmkdragResult.Failed(CODE_BAD_FROM, KEY_BAD_FROM)
        }
        // 落点越界不报错而夹紧：手指拖出列表边缘是常态，报错会让用户以为拖拽失效。
        if (input.to < 0 || input.to >= size) {
            val clamped = when {
                input.to < 0 -> 0
                input.to >= size -> size - 1
                else -> input.to
            }
            val by = input.to - clamped
            val delta = if (by < 0) -by else by
            return BmkdragResult.Degraded(insertAt = clamped, clampedBy = delta)
        }
        val noop = input.from == input.to
        val lo = if (input.from < input.to) input.from else input.to
        val hi = if (input.from > input.to) input.from else input.to
        return BmkdragResult.Ready(
            insertAt = input.to,
            shiftedFrom = lo,
            shiftedTo = hi,
            noop = noop
        )
    }

    /**
     * 指示线几何：itemHeight 为单行高度，gapIndex 为插入位，
     * topOffset 为列表顶部在视口内的偏移，viewportHeight 为视口高。
     * 落在视口外时给出需要滚动的量，正数向下滚、负数向上滚。
     */
    fun indicator(
        gapIndex: Int,
        itemHeight: Int,
        topOffset: Int,
        viewportHeight: Int,
        size: Int
    ): BmkdragIndicator {
        if (itemHeight <= 0 || viewportHeight <= 0 || size <= 0) {
            return BmkdragIndicator(gapIndex = 0, lineY = 0, needScroll = false, scrollBy = 0)
        }
        val index = when {
            gapIndex < 0 -> 0
            gapIndex > size -> size
            else -> gapIndex
        }
        val lineY = index * itemHeight + topOffset
        val below = lineY - (viewportHeight - itemHeight)
        val above = lineY - itemHeight
        return when {
            below > 0 -> BmkdragIndicator(index, lineY, needScroll = true, scrollBy = below)
            above < 0 -> BmkdragIndicator(index, lineY, needScroll = true, scrollBy = above)
            else -> BmkdragIndicator(index, lineY, needScroll = false, scrollBy = 0)
        }
    }

    /**
     * 数据层真正移动：把 from 位置元素抽走插到 to 位，其余顺势前移。
     * 为什么给一份纯函数：壳层动画结束后必须让数据顺序与视觉一致，这里一次算准，
     * 避免"动画做完了数据没动"这类只能靠肉眼发现的错位。
     */
    fun apply(order: List<Int>, from: Int, to: Int): List<Int> {
        if (order.isEmpty()) return order
        if (from < 0 || from >= order.size || to < 0 || to >= order.size) return order
        if (from == to) return order
        val out = order.toMutableList()
        val item = out.removeAt(from)
        out.add(to, item)
        return out
    }

    /** 相邻互换，用于"上移一格/下移一格"菜单动作，越界原样返回。 */
    fun swap(order: List<Int>, index: Int): List<Int> {
        if (index < 0 || index >= order.size - 1) return order
        val out = order.toMutableList()
        val tmp = out[index]
        out[index] = out[index + 1]
        out[index + 1] = tmp
        return out
    }

    companion object {
        const val CODE_BAD_FROM = 1
        const val KEY_TOO_FEW = "bmk.drag.too_few"
        const val KEY_BAD_FROM = "bmk.drag.invalid_from"
    }
}
