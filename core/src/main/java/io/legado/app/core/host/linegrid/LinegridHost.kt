package io.legado.app.core.host.linegrid

/**
 * 行网格对齐状态机（纯 JVM，纯算法；事件进结论出）。
 * 判据：① 第 i 行顶边 = 首行下沉 + i×行高 ② 行内基线 = 顶边 + 基线偏移，底边 = 顶边 + 行高
 * ③ 内容高 = 首行下沉 + 行数×行高 + 末行留白 ④ 下沉或留白超一行高记 Degraded
 * ⑤ 行高非正 / 基线越界 / 行数为负判 Failed ⑥ Ready/Degraded/Empty/Failed 四态封闭。
 */
class LinegridHost {

    var state: GridState = GridState(emptyList(), 0f, 0L)
        private set
    var stage: LinegridStage = LinegridStage.Empty
        private set
    var reason: String = ""
        private set
    var lastMark: LinegridMark = LinegridMark.PLAIN
        private set
    var stats: LinegridStats = LinegridStats.Empty
        private set

    private var rows: List<GridRow> = emptyList()
    private var degraded: Boolean = false
    private var contentHeight: Float = 0f

    /**
     * 事件入口：每条事件先计入事件总数，再按封闭集合分发。
     * 为什么行高/基线/行数校验与网格坐标折算收口在本入口：顶边、基线、底边与内容高的算式只随本入口推进，
     * 外部不就地改行序列，保证同一规格重复排版网格一致，复位只清结论而累计台账不清零。
     */
    fun dispatch(event: LinegridEvent): GridState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is LinegridEvent.Layout -> onLayout(event.lineCount, event.lineHeight, event.baseline, event.firstDrop, event.tailSpace, event.nowMs)
            is LinegridEvent.Reset -> onReset()
        }
    }

    private fun onLayout(
        lineCount: Int,
        lineHeight: Float,
        baseline: Float,
        firstDrop: Float,
        tailSpace: Float,
        nowMs: Long,
    ): GridState {
        if (stage == LinegridStage.Failed) return reject()
        if (!lineHeight.isFinite() || !baseline.isFinite() || !firstDrop.isFinite() || !tailSpace.isFinite()) {
            fail("排版参数含非有限浮点值：lineHeight=$lineHeight, baseline=$baseline, firstDrop=$firstDrop, tailSpace=$tailSpace")
            return publish(nowMs)
        }
        if (lineHeight <= 0f) {
            fail("行高非正：lineHeight=$lineHeight")
            return publish(nowMs)
        }
        if (baseline < 0f || baseline > lineHeight) {
            fail("基线越界：baseline=$baseline, lineHeight=$lineHeight")
            return publish(nowMs)
        }
        if (lineCount < 0) {
            fail("行数为负：lineCount=$lineCount")
            return publish(nowMs)
        }
        if (firstDrop < 0f || tailSpace < 0f) {
            fail("下沉或留白为负：firstDrop=$firstDrop, tailSpace=$tailSpace")
            return publish(nowMs)
        }
        if (lineCount == 0) {
            rows = emptyList()
            degraded = false
            contentHeight = 0f
            stage = LinegridStage.Empty
            lastMark = LinegridMark.PLAIN
            stats = stats.copy(successCount = stats.successCount + 1)
            return publish(nowMs)
        }
        val laid = List(lineCount) { index ->
            val top = firstDrop + index * lineHeight
            val baselineY = top + baseline
            val bottom = top + lineHeight
            GridRow(index, top, baselineY, bottom)
        }
        val dropOver = firstDrop > lineHeight
        val tailOver = tailSpace > lineHeight
        rows = laid
        degraded = dropOver || tailOver
        contentHeight = firstDrop + lineCount * lineHeight + tailSpace
        lastMark = when {
            dropOver -> LinegridMark.DROP_OVER
            tailOver -> LinegridMark.TAIL_OVER
            else -> LinegridMark.PLAIN
        }
        stats = stats.copy(
            laidRows = stats.laidRows + lineCount,
            degradedBatches = stats.degradedBatches + if (degraded) 1 else 0,
            successCount = stats.successCount + 1,
        )
        refreshStage()
        return publish(nowMs)
    }

    private fun onReset(): GridState {
        rows = emptyList()
        degraded = false
        contentHeight = 0f
        reason = ""
        stage = LinegridStage.Empty
        lastMark = LinegridMark.PLAIN
        return publish(0L)
    }

    private fun refreshStage() {
        if (stage == LinegridStage.Failed) return
        stage = when {
            rows.isEmpty() -> LinegridStage.Empty
            degraded -> LinegridStage.Degraded
            else -> LinegridStage.Ready
        }
    }

    private fun reject(): GridState {
        lastMark = LinegridMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish(state.nowMs)
    }

    private fun fail(cause: String) {
        reason = cause
        stage = LinegridStage.Failed
        lastMark = LinegridMark.FAILED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(nowMs: Long): GridState {
        state = GridState(rows, contentHeight, nowMs)
        return state
    }
}
