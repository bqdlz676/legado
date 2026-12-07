package io.legado.app.core.host.tabstack2

/**
 * 页签重叠堆叠状态机迁移器（纯 JVM 整数几何，可单测，不碰布局框架）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 层级顺序：选中页签 layer=0 压最上层；其余页签按原下标相对顺序依次排 layer=1,2,…
 * - ② 可见宽度：顶层全宽；第 d 层可见宽度 = max(0, width - [OVERLAP]*d)，整数截断。
 * - ③ 右移让位量：选中右侧的页签按 (index - selected) * OVERLAP 右移，左侧页签让位量为 0。
 * - ④ 宽度非正、选中下标越界进 Failed；空宽度列表落 Empty，不产生非法槽位。
 * - ⑤ 出现可见宽度为 0 的被遮挡页签记 HIDDEN，stage 落 Degraded。
 * - ⑥ 四态 Ready / Degraded（零宽遮挡）/ Empty（无页签）/ Failed（携带 reason，空串表正常）。
 *
 * Host 不取系统时钟；时间类入参一律由壳层以 Long 下发。
 */
class Tabstack2Host {

    private companion object {
        const val OVERLAP = 24
        const val MAX_WIDTH = 100000
        const val MAX_TABS = 64
    }

    /** 当前堆叠快照（不可变，外部只读）。 */
    var state: Tabstack2State = Tabstack2State(
        widths = emptyList(),
        selected = -1,
        slots = emptyList(),
        topIndex = -1,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Tabstack2Stage = Tabstack2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为空串，无 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Tabstack2Mark = Tabstack2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Tabstack2Stats = Tabstack2Stats.Empty
        private set

    private var everArranged: Boolean = false
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Tabstack2Event): Tabstack2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Tabstack2Event.Arrange -> onArrange(event.widths, event.selected)
            is Tabstack2Event.Reset -> onReset()
        }
    }

    private fun onArrange(widths: List<Int>, selected: Int): Tabstack2State {
        if (stage is Tabstack2Stage.Failed) {
            reject()
            return state
        }
        if (widths.isEmpty()) {
            everArranged = false
            degraded = false
            state = Tabstack2State(
                widths = emptyList(),
                selected = -1,
                slots = emptyList(),
                topIndex = -1,
            )
            stage = Tabstack2Stage.Empty
            lastMark = Tabstack2Mark.PLAIN
            reason = ""
            return state
        }
        if (widths.size > MAX_TABS) {
            fail("页签数量超上限：size=${widths.size}")
            return state
        }
        if (selected < 0 || selected >= widths.size) {
            fail("选中下标越界：selected=$selected, size=${widths.size}")
            return state
        }
        for (w in widths) {
            if (w <= 0 || w > MAX_WIDTH) {
                fail("页签宽度非法：width=$w")
                return state
            }
        }
        val order = ArrayList<Int>(widths.size)
        order.add(selected)
        for (i in widths.indices) {
            if (i != selected) {
                order.add(i)
            }
        }
        val layerOf = IntArray(widths.size)
        for (layer in order.indices) {
            layerOf[order[layer]] = layer
        }
        val slots = ArrayList<StackSlot>(widths.size)
        var hidden = 0
        for (i in widths.indices) {
            val layer = layerOf[i]
            val base = widths[i]
            val visible = if (layer == 0) base else (base - OVERLAP * layer).coerceAtLeast(0)
            val shift = if (i > selected) (i - selected) * OVERLAP else 0
            if (visible == 0) {
                hidden += 1
            }
            slots.add(
                StackSlot(
                    index = i,
                    layer = layer,
                    visibleWidth = visible,
                    shiftRight = shift,
                    selected = i == selected,
                ),
            )
        }
        state = Tabstack2State(
            widths = widths,
            selected = selected,
            slots = slots,
            topIndex = selected,
        )
        everArranged = true
        degraded = hidden > 0
        lastMark = if (hidden > 0) Tabstack2Mark.HIDDEN else Tabstack2Mark.PLAIN
        stats = stats.copy(
            arrangeCount = stats.arrangeCount + 1,
            hiddenCount = stats.hiddenCount + hidden,
        )
        if (degraded) {
            stats = stats.copy(degradedCount = stats.degradedCount + 1)
        }
        refreshStage()
        return state
    }

    private fun onReset(): Tabstack2State {
        everArranged = false
        degraded = false
        reason = ""
        lastMark = Tabstack2Mark.PLAIN
        state = Tabstack2State(
            widths = emptyList(),
            selected = -1,
            slots = emptyList(),
            topIndex = -1,
        )
        stage = Tabstack2Stage.Empty
        return state
    }

    private fun refreshStage() {
        stage = when {
            stage is Tabstack2Stage.Failed -> Tabstack2Stage.Failed
            !everArranged -> Tabstack2Stage.Empty
            degraded -> Tabstack2Stage.Degraded
            else -> Tabstack2Stage.Ready
        }
    }

    private fun reject() {
        lastMark = Tabstack2Mark.REJECTED
        stats = stats.copy(
            rejectedCount = stats.rejectedCount + 1,
            invalidCount = stats.invalidCount + 1,
        )
    }

    private fun fail(reason: String) {
        this.reason = reason
        stage = Tabstack2Stage.Failed
        lastMark = Tabstack2Mark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }
}
