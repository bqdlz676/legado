package io.legado.app.core.host.mandashgap

import io.legado.app.core.host.mandashgap.DashgapEvent
import io.legado.app.core.host.mandashgap.DashgapMark
import io.legado.app.core.host.mandashgap.DashgapStage
import io.legado.app.core.host.mandashgap.DashgapState
import io.legado.app.core.host.mandashgap.DashgapStats

/**
 * 间隙粘连评估器（纯 JVM 整数，可单测）。
 *
 * 职责：接收 [DashgapEvent]，按本包冻结的规则产出下一个 [DashgapState] 与显式
 * [DashgapStage]。视觉侧不得就地改状态，只能发事件；本包不读系统时钟，nowMs 由入参带入。
 *
 * 迁移要点（对应派单判据）：
 * - 判据①：gap / penWidth 为负，判 Failed，计 rejected；
 * - 判据②：penWidth 为零属非法笔宽，判 Failed，计 rejected；
 * - 判据③：粘连口径为间隙 ≤ 笔宽（gap <= penWidth），相等即粘连；
 * - 判据④：附加边距 margin = max(最低边距, penWidth / 2)，除法前笔宽已保证为正；
 * - 判据⑤：建议隙宽 suggestedGap = penWidth + margin；
 * - 判据⑥：Ready 间隙充裕；Degraded 粘连；Empty 未评估；Failed 非法参数。
 */
class DashgapHost {

    private companion object {
        /** 建议间隙的最低附加边距（整数像素），笔宽极细时也保留最小呼吸位。 */
        const val MIN_MARGIN: Int = 2
    }

    /** 当前评估快照（不可变，外部只读）。 */
    var state: DashgapState = DashgapState(gap = 0, penWidth = 0, stuck = false, suggestedGap = 0, margin = 0, nowMs = 0L)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: DashgapStage = DashgapStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: DashgapMark = DashgapMark.PLAIN
        private set

    /** 失败原因文案键；空串表示无失败。 */
    var reason: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: DashgapStats = DashgapStats.Empty
        private set

    /** 事件入口；事件总数无条件累计。 */
    fun dispatch(event: DashgapEvent): DashgapState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is DashgapEvent.Assess -> onAssess(event.gap, event.penWidth, event.nowMs)
            is DashgapEvent.Reset -> onReset()
        }
    }

    private fun onAssess(gap: Int, penWidth: Int, nowMs: Long): DashgapState {
        if (stage == DashgapStage.Failed) return reject()

        // 判据①：参数为负，判 Failed。
        if (gap < 0 || penWidth < 0) {
            fail("间隙或笔宽为负：gap=$gap penWidth=$penWidth")
            return publish(nowMs)
        }

        // 判据②：笔宽为零属非法口径，无法计算边距，判 Failed。
        if (penWidth == 0) {
            fail("笔宽非法：penWidth=$penWidth")
            return publish(nowMs)
        }

        // 判据③：间隙 ≤ 笔宽即粘连（含相等）。
        val stuck = gap <= penWidth

        // 判据④：笔宽为正，整数除法先判零在此成立；边距保留最低呼吸位。
        val half = penWidth / 2
        val margin = if (half > MIN_MARGIN) half else MIN_MARGIN

        // 判据⑤：建议隙宽 = 笔宽 + 附加边距。
        val suggestedGap = penWidth + margin

        state = DashgapState(
            gap = gap,
            penWidth = penWidth,
            stuck = stuck,
            suggestedGap = suggestedGap,
            margin = margin,
            nowMs = nowMs,
        )
        stage = if (stuck) DashgapStage.Degraded else DashgapStage.Ready
        lastMark = if (stuck) DashgapMark.STUCK else DashgapMark.PLAIN
        reason = ""
        stats = stats.copy(
            assessCount = stats.assessCount + 1,
            stuckCount = stats.stuckCount + if (stuck) 1 else 0,
            clearCount = stats.clearCount + if (!stuck) 1 else 0,
        )
        return state
    }

    private fun onReset(): DashgapState {
        state = DashgapState(gap = 0, penWidth = 0, stuck = false, suggestedGap = 0, margin = 0, nowMs = 0L)
        stage = DashgapStage.Empty
        reason = ""
        lastMark = DashgapMark.PLAIN
        return state
    }

    private fun reject(): DashgapState {
        lastMark = DashgapMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return state
    }

    private fun fail(cause: String) {
        reason = cause
        stage = DashgapStage.Failed
        lastMark = DashgapMark.FAILED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(nowMs: Long): DashgapState {
        state = state.copy(nowMs = nowMs)
        return state
    }
}
