package io.legado.app.core.host.gridshift

import io.legado.app.core.host.gridshift.GridshiftEvent
import io.legado.app.core.host.gridshift.GridshiftMark
import io.legado.app.core.host.gridshift.GridshiftStage
import io.legado.app.core.host.gridshift.GridshiftStats
import io.legado.app.core.host.gridshift.ShiftSpec
import io.legado.app.core.host.gridshift.ShiftSnapshot

/**
 * 格线粗细状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，
 * 内径推导与糊格判定收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟、不碰平台类型，时间戳由调用方入参带入）。
 *
 * 迁移要点（对应派单判据）：
 * - ② inner = side - 2 × thickness；thickness > side/4 计糊格；建议粗 = side/4。
 * - ⑤ 整除前先判零，side ≤ 0 落 Failed，不做除零兜底。
 * - ⑥ 四态 Ready / Degraded / Empty / Failed，全程无 null 兜底。
 */
class GridshiftHost {

    companion object {
        /** 糊格阈值分母：边长的四分之一（判据②）。 */
        const val SMUDGE_DENOM = 4

        /** 建议粗下限（整数单位）。 */
        const val SUGGEST_FLOOR = 1

        /** 失败原因：格线粗为负。 */
        const val REASON_THICKNESS_NEGATIVE = "grid.shift.thickness_negative"

        /** 失败原因：格边长非法。 */
        const val REASON_SIDE_ILLEGAL = "grid.shift.side_illegal"

        /** 失败原因：内径被格线吞尽。 */
        const val REASON_OVERLAP = "grid.shift.overlap"
    }

    /** 当前格线快照（不可变，外部只读）。 */
    var state: ShiftSnapshot = ShiftSnapshot(0, 0, false, false, SUGGEST_FLOOR)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: GridshiftStage = GridshiftStage.Empty
        private set

    /** 失败原因键；常规态为空串，不用 null 占位。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: GridshiftMark = GridshiftMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: GridshiftStats = GridshiftStats.Empty
        private set

    /** 格线粗是否已设置；未设置落 Empty（判据⑥）。 */
    private var thicknessSet: Boolean = false

    /** 格边长是否已设置。 */
    private var sideSet: Boolean = false

    /** 当前格线粗。 */
    private var thickness: Int = 0

    /** 当前格边长。 */
    private var side: Int = 0

    /** 降级置位：发生过糊格即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: GridshiftEvent): ShiftSnapshot {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is GridshiftEvent.SetThickness -> onSetThickness(event.thickness)
            is GridshiftEvent.SetSide -> onSetSide(event.side)
            GridshiftEvent.Reset -> onReset()
        }
    }

    private fun onSetThickness(t: Int): ShiftSnapshot {
        if (stage == GridshiftStage.Failed) {
            return reject()
        }
        if (t < 0) {
            enterFailed(REASON_THICKNESS_NEGATIVE)
            return publish()
        }
        thickness = t
        thicknessSet = true
        recompute()
        stats = stats.copy(successCount = stats.successCount + 1)
        return publish()
    }

    private fun onSetSide(s: Int): ShiftSnapshot {
        if (stage == GridshiftStage.Failed) {
            return reject()
        }
        if (s <= 0) {
            enterFailed(REASON_SIDE_ILLEGAL)
            return publish()
        }
        side = s
        sideSet = true
        recompute()
        stats = stats.copy(successCount = stats.successCount + 1)
        return publish()
    }

    /** 整除守卫：除数为零返回 0，绝不触发除零异常（判据⑤）。 */
    private fun guardDivide(dividend: Int, divisor: Int): Int {
        if (divisor == 0) {
            return 0
        }
        return dividend / divisor
    }

    /** 由当前粗与边长推导内径、糊格与建议粗（判据②）。 */
    private fun computeShift(): ShiftSnapshot {
        val quarter = guardDivide(side, SMUDGE_DENOM)
        val inner = side - 2 * thickness
        val overlap = inner <= 0
        val smudged = thickness > quarter
        val suggested = if (quarter < SUGGEST_FLOOR) SUGGEST_FLOOR else quarter
        return ShiftSnapshot(inner, quarter, smudged, overlap, suggested)
    }

    private fun recompute() {
        if (!thicknessSet || !sideSet) {
            stage = GridshiftStage.Empty
            reason = ""
            lastMark = GridshiftMark.PLAIN
            return
        }
        val snapshot = computeShift()
        state = snapshot
        when {
            snapshot.overlap -> enterFailed(REASON_OVERLAP)
            snapshot.smudged -> {
                degraded = true
                stats = stats.copy(smudgedCount = stats.smudgedCount + 1)
                lastMark = GridshiftMark.SMUDGED
                refreshStage()
            }
            else -> {
                lastMark = GridshiftMark.PLAIN
                if (!degraded) {
                    stats = stats.copy(cleanCount = stats.cleanCount + 1)
                }
                refreshStage()
            }
        }
    }

    private fun refreshStage() {
        if (stage == GridshiftStage.Failed) {
            return
        }
        stage = when {
            !thicknessSet || !sideSet -> GridshiftStage.Empty
            degraded -> GridshiftStage.Degraded
            else -> GridshiftStage.Ready
        }
    }

    private fun enterFailed(reasonKey: String) {
        stage = GridshiftStage.Failed
        reason = reasonKey
        lastMark = GridshiftMark.REJECTED
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun reject(): ShiftSnapshot {
        lastMark = GridshiftMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun onReset(): ShiftSnapshot {
        thicknessSet = false
        sideSet = false
        thickness = 0
        side = 0
        degraded = false
        stage = GridshiftStage.Empty
        reason = ""
        lastMark = GridshiftMark.PLAIN
        state = ShiftSnapshot(0, 0, false, false, SUGGEST_FLOOR)
        return publish()
    }

    private fun publish(): ShiftSnapshot = state

    /** 当前规格只读视图，供壳层回显粗与边长。 */
    fun spec(): ShiftSpec = ShiftSpec(thickness, side)
}
