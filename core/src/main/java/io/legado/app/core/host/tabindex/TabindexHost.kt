package io.legado.app.core.host.tabindex

/**
 * 页签纵向排布状态机迁移器（纯 JVM 整数几何，可单测，不碰布局框架）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 间距固定 [GAP] 整数像素；扣除间距后余量平摊到每个页签：rawHeight = (pageHeight - (count-1)*gap) / count。
 * - ② 摊出的 rawHeight ≥ [MIN_HEIGHT] 时常规排布；否则压到最小高度 36，compressed 置真。
 * - ③ 压缩后占用 count*36 + (count-1)*gap 仍大于页高时记 overflow，stage 落 Degraded。
 * - ④ count 为 0 落 Empty；count 越界或页高非法进 Failed，不产生非法槽位。
 * - ⑤ 槽位 top 从 0 起按 i*(height+gap) 递增；除零已先判 count > 0。
 * - ⑥ 四态 Ready / Degraded（压缩或溢出）/ Empty（无页签）/ Failed（携带 reason，空串表正常）。
 *
 * Host 不取系统时钟；时间类入参一律由壳层以 Long 下发。
 */
class TabindexHost {

    private companion object {
        const val MIN_HEIGHT = 36
        const val GAP = 8
        const val MAX_COUNT = 1000
        const val MAX_HEIGHT = 100000
    }

    /** 当前排布快照（不可变，外部只读）。 */
    var state: TabindexState = TabindexState(
        count = 0,
        pageHeight = 0,
        slots = emptyList(),
        compressed = false,
        overflow = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: TabindexStage = TabindexStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串，无 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: TabindexMark = TabindexMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: TabindexStats = TabindexStats.Empty
        private set

    private var everLaidOut: Boolean = false
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: TabindexEvent): TabindexState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is TabindexEvent.Layout -> onLayout(event.count, event.pageHeight)
            is TabindexEvent.Reset -> onReset()
        }
    }

    private fun onLayout(count: Int, pageHeight: Int): TabindexState {
        if (stage is TabindexStage.Failed) {
            reject()
            return state
        }
        if (count < 0 || count > MAX_COUNT) {
            fail("页签数量越界：count=$count")
            return state
        }
        if (pageHeight < 1 || pageHeight > MAX_HEIGHT) {
            fail("页高非法：pageHeight=$pageHeight")
            return state
        }
        if (count == 0) {
            everLaidOut = false
            degraded = false
            state = TabindexState(
                count = 0,
                pageHeight = pageHeight,
                slots = emptyList(),
                compressed = false,
                overflow = false,
            )
            stage = TabindexStage.Empty
            lastMark = TabindexMark.PLAIN
            reason = ""
            return state
        }
        val gap = GAP
        val spare = pageHeight - (count - 1) * gap
        val rawHeight = spare / count
        val compressed = rawHeight < MIN_HEIGHT
        val height = if (compressed) MIN_HEIGHT else rawHeight
        val occupied = count * height + (count - 1) * gap
        val overflow = occupied > pageHeight
        val slots = buildSlots(count, height, gap)
        state = TabindexState(
            count = count,
            pageHeight = pageHeight,
            slots = slots,
            compressed = compressed,
            overflow = overflow,
        )
        everLaidOut = true
        degraded = compressed || overflow
        lastMark = when {
            overflow -> TabindexMark.OVERFLOW
            compressed -> TabindexMark.COMPRESSED
            else -> TabindexMark.PLAIN
        }
        if (compressed) {
            stats = stats.copy(compressedCount = stats.compressedCount + 1)
        }
        if (overflow) {
            stats = stats.copy(overflowCount = stats.overflowCount + 1)
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return state
    }

    private fun buildSlots(count: Int, height: Int, gap: Int): List<TabSlot> {
        val out = ArrayList<TabSlot>(count)
        for (i in 0 until count) {
            val top = i * (height + gap)
            out.add(TabSlot(index = i, top = top, height = height, gap = gap))
        }
        return out
    }

    private fun onReset(): TabindexState {
        everLaidOut = false
        degraded = false
        reason = ""
        lastMark = TabindexMark.PLAIN
        state = TabindexState(
            count = 0,
            pageHeight = 0,
            slots = emptyList(),
            compressed = false,
            overflow = false,
        )
        stage = TabindexStage.Empty
        return state
    }

    private fun refreshStage() {
        stage = when {
            stage is TabindexStage.Failed -> TabindexStage.Failed
            !everLaidOut -> TabindexStage.Empty
            degraded -> TabindexStage.Degraded
            else -> TabindexStage.Ready
        }
    }

    private fun reject() {
        lastMark = TabindexMark.REJECTED
        stats = stats.copy(
            rejectedCount = stats.rejectedCount + 1,
            invalidCount = stats.invalidCount + 1,
        )
    }

    private fun fail(reason: String) {
        this.reason = reason
        stage = TabindexStage.Failed
        lastMark = TabindexMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }
}
