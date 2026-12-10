package io.legado.app.core.host.tablepin

/**
 * 表头吸附状态机（纯 JVM，纯算法；事件进结论出）。
 * 判据：① 纵向偏移大于 0 即表头吸附，固定位置取偏移量 ② 横向偏移下，列右缘仍在视口内方可见
 * ③ 右缘不超过偏移量的非冻结列记入 slippedColumns ④ 前 frozenCount 列为冻结列，始终可见、不参与滑出
 * ⑤ 列宽为负 / 冻结列数越界判 Failed；负偏移夹回 0 记 Degraded ⑥ Ready/Degraded/Empty/Failed 四态封闭。
 */
class TablepinHost {

    var state: PinState = PinState(0, false, emptyList(), emptyList(), emptyList(), 0L)
        private set
    var stage: TablepinStage = TablepinStage.Empty
        private set
    var reason: String = ""
        private set
    var lastMark: TablepinMark = TablepinMark.PLAIN
        private set
    var stats: TablepinStats = TablepinStats.Empty
        private set

    /**
     * 事件入口：每条事件先计入事件总数，再按封闭集合分发。
     * 为什么事件收口在这一个分派：偏移夹取、可见性与冻结列归属只此一处改内部列态，
     * 外部不就地改列偏移与滑出标记，保证 Ready/Degraded/Empty/Failed 四态迁移与可见口径一致。
     */
    fun dispatch(event: TablepinEvent): PinState {
        return when (event) {
            is TablepinEvent.Scroll -> {
                stats = stats.copy(eventTotal = stats.eventTotal + 1)
                onScroll(
                    event.scrollOffsetY,
                    event.scrollOffsetX,
                    event.columnWidths,
                    event.frozenCount,
                    event.nowMs,
                )
            }
            // Reset 只回空快照，不计入事件总数。
            is TablepinEvent.Reset -> onReset()
        }
    }

    private fun onScroll(
        scrollOffsetY: Int,
        scrollOffsetX: Int,
        columnWidths: List<Int>,
        frozenCount: Int,
        nowMs: Long,
    ): PinState {
        if (stage == TablepinStage.Failed) return reject()
        if (columnWidths.any { it < 0 }) {
            fail("列宽为负")
            return publish(nowMs)
        }
        if (frozenCount < 0 || frozenCount > columnWidths.size) {
            fail("冻结列数越界：frozenCount=$frozenCount, size=${columnWidths.size}")
            return publish(nowMs)
        }
        if (columnWidths.isEmpty()) {
            stage = TablepinStage.Empty
            lastMark = TablepinMark.PLAIN
            stats = stats.copy(successCount = stats.successCount + 1)
            return publish(nowMs)
        }
        val clamped = scrollOffsetY < 0 || scrollOffsetX < 0
        val offY = maxOf(0, scrollOffsetY)
        val offX = maxOf(0, scrollOffsetX)
        var x = 0
        val columns = mutableListOf<PinnedColumn>()
        val slipped = mutableListOf<Int>()
        columnWidths.forEachIndexed { index, width ->
            val isFrozen = index < frozenCount
            val visible = isFrozen || x + width > offX
            if (!isFrozen && !visible) {
                slipped += index
            }
            columns += PinnedColumn(index, x - offX, visible)
            x += width
        }
        val frozen = (0 until frozenCount).toList()
        val pinned = offY > 0
        lastMark = if (clamped) TablepinMark.CLAMPED else TablepinMark.PLAIN
        stage = if (clamped) TablepinStage.Degraded else TablepinStage.Ready
        stats = stats.copy(
            pinnedCount = stats.pinnedCount + if (pinned) 1 else 0,
            slippedCount = stats.slippedCount + slipped.size,
            clampedCount = stats.clampedCount + if (clamped) 1 else 0,
            successCount = stats.successCount + 1,
        )
        state = PinState(offY, pinned, columns, slipped, frozen, nowMs)
        return state
    }

    private fun onReset(): PinState {
        reason = ""
        stage = TablepinStage.Empty
        lastMark = TablepinMark.PLAIN
        state = PinState(0, false, emptyList(), emptyList(), emptyList(), 0L)
        return state
    }

    private fun reject(): PinState {
        lastMark = TablepinMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return state
    }

    private fun fail(cause: String) {
        reason = cause
        stage = TablepinStage.Failed
        lastMark = TablepinMark.FAILED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(nowMs: Long): PinState = state.let {
        state = it.copy(nowMs = nowMs)
        state
    }
}
