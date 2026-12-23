package io.legado.app.core.host.latticecell

/**
 * 菱格压印 · 版心分格状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单主题：版心宽高与菱边长 → 横纵菱数、余边能否对称）：
 * - 菱边 <= 0 无法成格，落 [CellStage.Empty]，输出全零哨兵；
 * - 版心宽或高 <= 0 属非法，落 [CellStage.Failed]，原因以字符串携带；
 * - 合法输入下横菱数 = 宽 / 边、纵菱数 = 高 / 边，余边 = 取模；余宽与余高同为偶即可对称留白；
 * - 对称落 [CellStage.Ready]，余边为奇落 [CellStage.Degraded]；Reset 清空分格结果。
 */
class LatticecellHost {

    /** 当前分格快照（不可变，外部只读）。 */
    var state: CellLayout = CellLayout(0, 0, 0, 0, symmetric = false, nowMs = 0L)
        private set

    /** 宿主显式状态。 */
    var stage: CellStage = CellStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串哨兵，不做 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: CellVerdict = CellVerdict.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: LatticecellStats = LatticecellStats.Empty
        private set

    /** 事件入口。 */
    fun dispatch(event: CellEvent): CellLayout {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is CellEvent.Plan -> onPlan(event.width, event.height, event.edge, event.nowMs)
            is CellEvent.FrameIllegal -> onFrameIllegal(event.reason, event.nowMs)
            CellEvent.Reset -> onReset()
        }
        return state
    }

    private fun onPlan(width: Int, height: Int, edge: Int, nowMs: Long) {
        if (edge <= 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1, planCount = stats.planCount + 1)
            stage = CellStage.Empty
            lastMark = CellVerdict.INVALID
            reason = ""
            publish(0, 0, 0, 0, symmetric = false, nowMs)
            return
        }
        if (width <= 0 || height <= 0) {
            stats = stats.copy(failedCount = stats.failedCount + 1, planCount = stats.planCount + 1)
            stage = CellStage.Failed
            lastMark = CellVerdict.INVALID
            reason = "frame dimension non-positive"
            publish(0, 0, 0, 0, symmetric = false, nowMs)
            return
        }
        val cols = width / edge
        val rows = height / edge
        val remW = width % edge
        val remH = height % edge
        val symmetric = remW % 2 == 0 && remH % 2 == 0
        stats = stats.copy(
            planCount = stats.planCount + 1,
            symmetricCount = stats.symmetricCount + if (symmetric) 1 else 0,
            asymmetricCount = stats.asymmetricCount + if (symmetric) 0 else 1,
        )
        stage = if (symmetric) CellStage.Ready else CellStage.Degraded
        lastMark = if (symmetric) CellVerdict.PLAIN else CellVerdict.ASYMMETRIC
        reason = ""
        publish(cols, rows, remW, remH, symmetric, nowMs)
    }

    private fun onFrameIllegal(reason: String, nowMs: Long) {
        stats = stats.copy(failedCount = stats.failedCount + 1)
        stage = CellStage.Failed
        lastMark = CellVerdict.INVALID
        this.reason = reason
        publish(0, 0, 0, 0, symmetric = false, nowMs)
    }

    private fun onReset() {
        stage = CellStage.Empty
        lastMark = CellVerdict.PLAIN
        reason = ""
        publish(0, 0, 0, 0, symmetric = false, nowMs = 0L)
    }

    private fun publish(cols: Int, rows: Int, remW: Int, remH: Int, symmetric: Boolean, nowMs: Long) {
        state = CellLayout(
            cols = cols,
            rows = rows,
            remW = remW,
            remH = remH,
            symmetric = symmetric,
            nowMs = nowMs,
        )
    }
}
