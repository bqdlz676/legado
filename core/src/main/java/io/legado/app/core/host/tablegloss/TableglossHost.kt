package io.legado.app.core.host.tablegloss

/**
 * 表注落位状态机（纯 JVM，纯算法；事件进结论出）。
 * 判据：① 注文折算行数 = 向上取整(注文字数 / 每行容字) ② 表下剩余行数够用落 Below，不够改 Side
 * ③ 注号序按输入顺序从 1 连续编号，不随落位跳动 ④ 表下侧栏混排记 Degraded
 * ⑤ 表下行数为负 / 每行容字非正 / 注文长度或行号为负判 Failed ⑥ Ready/Degraded/Empty/Failed 四态封闭。
 */
class TableglossHost {

    var state: GlossState = GlossState(emptyList(), 0L)
        private set
    var stage: TableglossStage = TableglossStage.Empty
        private set
    var reason: String = ""
        private set
    var lastMark: TableglossMark = TableglossMark.PLAIN
        private set
    var stats: TableglossStats = TableglossStats.Empty
        private set

    private var entries: List<GlossNote> = emptyList()

    /**
     * 事件入口：每条事件先计入事件总数，再按封闭集合分发。
     * 为什么事件收口在这一个分派：行数折算、落位分配与连续编号只此一处改内部注目，
     * 外部不就地改注号落位，保证 Ready/Degraded/Empty/Failed 四态迁移与落位口径一致。
     */
    fun dispatch(event: TableglossEvent): GlossState {
        return when (event) {
            // Reset 是状态复位，不计入事件总数。
            is TableglossEvent.Compile -> {
                stats = stats.copy(eventTotal = stats.eventTotal + 1)
                onCompile(event.belowLines, event.charsPerLine, event.notes, event.nowMs)
            }
            is TableglossEvent.Reset -> onReset()
        }
    }

    private fun onCompile(belowLines: Int, charsPerLine: Int, notes: List<GlossInput>, nowMs: Long): GlossState {
        if (stage == TableglossStage.Failed) return reject()
        if (belowLines < 0) {
            fail("表下可用行数为负：belowLines=$belowLines")
            return publish(nowMs)
        }
        if (charsPerLine <= 0) {
            fail("每行容字非正：charsPerLine=$charsPerLine")
            return publish(nowMs)
        }
        if (notes.any { it.textLength < 0 || it.rowIndex < 0 }) {
            fail("注文长度或挂行号为负")
            return publish(nowMs)
        }
        if (notes.isEmpty()) {
            entries = emptyList()
            stage = TableglossStage.Empty
            lastMark = TableglossMark.PLAIN
            stats = stats.copy(successCount = stats.successCount + 1)
            return publish(nowMs)
        }
        var orderNo = 0
        var belowCount = 0
        var sideCount = 0
        val compiled = notes.map { note ->
            orderNo += 1
            val needed = if (note.textLength == 0) 0 else ceilLines(note.textLength, charsPerLine)
            // 落位按单条注文所需行数与表下可用总行数比较；逐条独立判定，不按输入顺序扣减剩余行。
            val placement = if (needed <= belowLines) {
                belowCount += 1
                GlossPlacement.Below
            } else {
                sideCount += 1
                GlossPlacement.Side
            }
            GlossNote(note.noteId, note.rowIndex, note.textLength, needed, placement, orderNo)
        }
        entries = compiled
        lastMark = when {
            sideCount == 0 -> TableglossMark.PLAIN
            belowCount == 0 -> TableglossMark.SIDE
            else -> TableglossMark.DEGRADED
        }
        stage = if (sideCount == 0) TableglossStage.Ready else TableglossStage.Degraded
        stats = stats.copy(
            belowCount = stats.belowCount + belowCount,
            sideCount = stats.sideCount + sideCount,
            successCount = stats.successCount + 1,
        )
        return publish(nowMs)
    }

    private fun onReset(): GlossState {
        entries = emptyList()
        reason = ""
        stage = TableglossStage.Empty
        lastMark = TableglossMark.PLAIN
        return publish(0L)
    }

    private fun ceilLines(chars: Int, perLine: Int): Int = (chars + perLine - 1) / perLine

    private fun reject(): GlossState {
        lastMark = TableglossMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish(state.nowMs)
    }

    private fun fail(cause: String) {
        reason = cause
        stage = TableglossStage.Failed
        lastMark = TableglossMark.FAILED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(nowMs: Long): GlossState {
        state = GlossState(entries, nowMs)
        return state
    }
}
