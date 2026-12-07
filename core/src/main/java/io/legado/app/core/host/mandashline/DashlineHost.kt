package io.legado.app.core.host.mandashline

import io.legado.app.core.host.mandashline.DashlineEvent
import io.legado.app.core.host.mandashline.DashlineMark
import io.legado.app.core.host.mandashline.DashlineStage
import io.legado.app.core.host.mandashline.DashlineState
import io.legado.app.core.host.mandashline.DashlineStats

/**
 * 描虚线状态机迁移器（纯 JVM 整数，可单测）。
 *
 * 职责：接收 [DashlineEvent]，按本包冻结的迁移规则产出下一个 [DashlineState] 与显式
 * [DashlineStage]。视觉侧不得就地改状态，只能发事件；本包不读系统时钟，nowMs 由入参带入。
 *
 * 迁移要点（对应派单判据）：
 * - 判据①：lineLength / dashLen / gapLen 任一为负，判 Failed，计 rejected；
 * - 判据②：dashLen 为零无法构成周期，判 Failed，计 rejected；
 * - 判据③：lineLength 为零落 Empty，不算降级；
 * - 判据④：period = dashLen + gapLen，整周期数 = lineLength / period，余数 = lineLength % period，
 *   除法前 period 已保证为正整数；
 * - 判据⑤：segmentCount = 整周期数 +（余数 > 0 时 1）；solidTotal = 整周期数 × dashLen + 末段实线；
 *   余数 ≥ dashLen 记末段补齐（lastPadded），余数 < dashLen 记末段过短（shortTail）；
 * - 判据⑥：Ready 常规；Degraded 末段过短或间隙为零；Empty 未配置 / 线长为零；Failed 非法参数。
 */
class DashlineHost {

    /** 当前描线快照（不可变，外部只读）。 */
    var state: DashlineState = DashlineState(segmentCount = 0, lastPadded = false, solidTotal = 0, remainder = 0, nowMs = 0L)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: DashlineStage = DashlineStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: DashlineMark = DashlineMark.PLAIN
        private set

    /** 失败原因文案键；空串表示无失败。 */
    var reason: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: DashlineStats = DashlineStats.Empty
        private set

    /** 事件入口；事件总数无条件累计。 */
    fun dispatch(event: DashlineEvent): DashlineState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is DashlineEvent.Configure -> onConfigure(event.lineLength, event.dashLen, event.gapLen, event.nowMs)
            is DashlineEvent.Reset -> onReset()
        }
    }

    private fun onConfigure(lineLength: Int, dashLen: Int, gapLen: Int, nowMs: Long): DashlineState {
        if (stage == DashlineStage.Failed) return reject()

        // 判据①：任一参数为负，判 Failed。
        if (lineLength < 0 || dashLen < 0 || gapLen < 0) {
            fail("描线参数为负：line=$lineLength dash=$dashLen gap=$gapLen")
            return publish(nowMs)
        }

        // 判据②：段长为零无法构成周期，判 Failed。
        if (dashLen == 0) {
            fail("虚线段长为零：dashLen=$dashLen")
            return publish(nowMs)
        }

        // 判据③：线长为零落 Empty，不算降级。
        if (lineLength == 0) {
            state = DashlineState(segmentCount = 0, lastPadded = false, solidTotal = 0, remainder = 0, nowMs = nowMs)
            stage = DashlineStage.Empty
            lastMark = DashlineMark.PLAIN
            reason = ""
            stats = stats.copy(configuredCount = stats.configuredCount + 1)
            return state
        }

        // 判据④：周期为正（dashLen > 0 且 gapLen ≥ 0），除法先判零在此成立。
        val period = dashLen + gapLen
        val fullPeriods = lineLength / period
        val remainder = lineLength % period

        // 判据⑤：末段实线取余数与段长的较小者；补齐口径为余数达到整段长。
        val tailSolid = when {
            remainder == 0 -> 0
            remainder < dashLen -> remainder
            else -> dashLen
        }
        val lastPadded = remainder > 0 && remainder >= dashLen
        val shortTail = remainder > 0 && remainder < dashLen
        val segmentCount = fullPeriods + if (remainder > 0) 1 else 0
        val solidTotal = fullPeriods * dashLen + tailSolid

        val degraded = gapLen == 0 || shortTail
        state = DashlineState(
            segmentCount = segmentCount,
            lastPadded = lastPadded,
            solidTotal = solidTotal,
            remainder = remainder,
            nowMs = nowMs,
        )
        stage = if (degraded) DashlineStage.Degraded else DashlineStage.Ready
        lastMark = when {
            shortTail -> DashlineMark.SHORT_TAIL
            lastPadded -> DashlineMark.PADDED
            else -> DashlineMark.PLAIN
        }
        reason = ""
        stats = stats.copy(
            configuredCount = stats.configuredCount + 1,
            paddedCount = stats.paddedCount + if (lastPadded) 1 else 0,
            shortTailCount = stats.shortTailCount + if (shortTail) 1 else 0,
        )
        return state
    }

    private fun onReset(): DashlineState {
        state = DashlineState(segmentCount = 0, lastPadded = false, solidTotal = 0, remainder = 0, nowMs = 0L)
        stage = DashlineStage.Empty
        reason = ""
        lastMark = DashlineMark.PLAIN
        return state
    }

    private fun reject(): DashlineState {
        lastMark = DashlineMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return state
    }

    private fun fail(cause: String) {
        reason = cause
        stage = DashlineStage.Failed
        lastMark = DashlineMark.FAILED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(nowMs: Long): DashlineState {
        state = state.copy(nowMs = nowMs)
        return state
    }
}
