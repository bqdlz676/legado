package io.legado.app.core.host.mandashblank

import io.legado.app.core.host.mandashblank.DashblankEvent
import io.legado.app.core.host.mandashblank.DashblankMark
import io.legado.app.core.host.mandashblank.DashblankReason
import io.legado.app.core.host.mandashblank.DashblankStage
import io.legado.app.core.host.mandashblank.DashblankState
import io.legado.app.core.host.mandashblank.DashblankStats

/**
 * 空态识别器（纯 JVM 整数，可单测）。
 *
 * 职责：接收 [DashblankEvent]，按本包冻结的优先级规则产出下一个 [DashblankState] 与显式
 * [DashblankStage]。视觉侧不得就地改状态，只能发事件；本包不读系统时钟，nowMs 由入参带入。
 *
 * 迁移要点（对应派单判据）：
 * - 判据①：lineLength / penWidth / gap 为负，判 Failed，计 rejected；
 * - 判据②：线长为零 → [DashblankReason.LineLengthZero]，文案键 zero_length；
 * - 判据③：笔宽非正 → [DashblankReason.PenWidthInvalid]，文案键 pen_invalid；
 * - 判据④：间隙为零 → [DashblankReason.GapZero]，文案键 gap_zero；
 * - 判据⑤：命中优先级 线长 → 笔宽 → 间隙，同类空态只报最先命中的一项；
 * - 判据⑥：Ready 参数合法；Empty 未检查 / 命中空态；Failed 参数为负；Degraded 为保留位。
 */
class DashblankHost {

    private companion object {
        /** 文案键：线长为零。 */
        const val KEY_ZERO_LENGTH: String = "mandash.blank.zero_length"

        /** 文案键：笔宽非法。 */
        const val KEY_PEN_INVALID: String = "mandash.blank.pen_invalid"

        /** 文案键：间隙为零。 */
        const val KEY_GAP_ZERO: String = "mandash.blank.gap_zero"

        /** 修复建议：线长为零。 */
        const val SUG_ZERO_LENGTH: String = "线长为零，请输入大于零的描线长度"

        /** 修复建议：笔宽非法。 */
        const val SUG_PEN_INVALID: String = "笔宽非法，请输入正整数笔宽"

        /** 修复建议：间隙为零。 */
        const val SUG_GAP_ZERO: String = "间隙为零，相邻墨线将粘连，请输入大于零的间隙"
    }

    /** 当前空态快照（不可变，外部只读）。 */
    var state: DashblankState = DashblankState(key = "", suggestion = "", reason = DashblankReason.Valid, nowMs = 0L)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: DashblankStage = DashblankStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: DashblankMark = DashblankMark.PLAIN
        private set

    /** 失败原因文案键；空串表示无失败。 */
    var reason: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: DashblankStats = DashblankStats.Empty
        private set

    /** 事件入口；事件总数无条件累计。 */
    fun dispatch(event: DashblankEvent): DashblankState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is DashblankEvent.Inspect -> onInspect(event.lineLength, event.penWidth, event.gap, event.nowMs)
            is DashblankEvent.Reset -> onReset()
        }
    }

    private fun onInspect(lineLength: Int, penWidth: Int, gap: Int, nowMs: Long): DashblankState {
        if (stage == DashblankStage.Failed) return reject()

        // 判据①：任一参数为负，判 Failed。
        if (lineLength < 0 || penWidth < 0 || gap < 0) {
            fail("参数为负：line=$lineLength pen=$penWidth gap=$gap")
            return publish(nowMs)
        }

        // 判据⑤：优先级 线长 → 笔宽 → 间隙，先命中先报。
        when {
            // 判据②：线长为零。
            lineLength == 0 -> {
                state = DashblankState(
                    key = KEY_ZERO_LENGTH,
                    suggestion = SUG_ZERO_LENGTH,
                    reason = DashblankReason.LineLengthZero,
                    nowMs = nowMs,
                )
                stage = DashblankStage.Empty
                lastMark = DashblankMark.BLANK
                reason = ""
                stats = stats.copy(
                    blankCount = stats.blankCount + 1,
                    zeroLengthCount = stats.zeroLengthCount + 1,
                )
            }

            // 判据③：笔宽非正。
            penWidth <= 0 -> {
                state = DashblankState(
                    key = KEY_PEN_INVALID,
                    suggestion = SUG_PEN_INVALID,
                    reason = DashblankReason.PenWidthInvalid,
                    nowMs = nowMs,
                )
                stage = DashblankStage.Empty
                lastMark = DashblankMark.BLANK
                reason = ""
                stats = stats.copy(
                    blankCount = stats.blankCount + 1,
                    penInvalidCount = stats.penInvalidCount + 1,
                )
            }

            // 判据④：间隙为零。
            gap == 0 -> {
                state = DashblankState(
                    key = KEY_GAP_ZERO,
                    suggestion = SUG_GAP_ZERO,
                    reason = DashblankReason.GapZero,
                    nowMs = nowMs,
                )
                stage = DashblankStage.Empty
                lastMark = DashblankMark.BLANK
                reason = ""
                stats = stats.copy(
                    blankCount = stats.blankCount + 1,
                    gapZeroCount = stats.gapZeroCount + 1,
                )
            }

            // 参数齐备且合法。
            else -> {
                state = DashblankState(
                    key = "",
                    suggestion = "",
                    reason = DashblankReason.Valid,
                    nowMs = nowMs,
                )
                stage = DashblankStage.Ready
                lastMark = DashblankMark.PLAIN
                reason = ""
            }
        }
        return state
    }

    private fun onReset(): DashblankState {
        state = DashblankState(key = "", suggestion = "", reason = DashblankReason.Valid, nowMs = 0L)
        stage = DashblankStage.Empty
        reason = ""
        lastMark = DashblankMark.PLAIN
        return state
    }

    private fun reject(): DashblankState {
        lastMark = DashblankMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return state
    }

    private fun fail(cause: String) {
        reason = cause
        stage = DashblankStage.Failed
        lastMark = DashblankMark.FAILED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(nowMs: Long): DashblankState {
        state = state.copy(nowMs = nowMs)
        return state
    }
}
