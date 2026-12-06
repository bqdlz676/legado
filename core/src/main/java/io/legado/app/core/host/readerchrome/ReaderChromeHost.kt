package io.legado.app.core.host.readerchrome

import io.legado.app.core.host.readerchrome.ChromeEvent
import io.legado.app.core.host.readerchrome.ChromeMark
import io.legado.app.core.host.readerchrome.ChromeStage
import io.legado.app.core.host.readerchrome.ChromeState

/**
 * 阅读页顶底栏显隐状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 顶、底栏各自独立记录显隐；[ChromeEvent.Toggle] 同时翻转两者，Show / Hide 一并置位；
 * - [ChromeEvent.ScheduleHide] 记录到期时刻；[ChromeEvent.Tick] 到点自动隐藏并计 autoHidden；
 * - [ChromeEvent.Suppress] 开启期间，Show / Hide / Toggle 一律不改状态，计 suppressed；
 * - 距上次交互不足 [DEFER_WINDOW_MS] 的排期不重复计时（顺延保留既有到期时刻），计 deferred；
 * - 已隐状态下 Hide 幂等空转，不重复计 autoHidden；
 * - 三态 Ready / Degraded(有顺延) / Empty(未初始化) / Failed。
 *
 * 本类不读系统时钟：nowMs、atMs 全部由事件入参携带。
 */
class ReaderChromeHost {

    /** 当前栏位快照（不可变，外部只读）。 */
    var state: ChromeState = ChromeState(
        topVisible = true,
        bottomVisible = true,
        autoHideAtMs = null,
        suppressed = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ChromeStage = ChromeStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ChromeMark = ChromeMark.PLAIN
        private set

    /** 最近一次可读提示码（无则 null）。 */
    var lastHint: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReaderChromeStats = ReaderChromeStats.Empty
        private set

    /** 上次带时钟的交互时刻（ScheduleHide.atMs / Tick.nowMs）；null 表示尚未交互。 */
    private var lastInteractionMs: Long? = null

    /** 是否已经收到过有效事件（区分 Empty 未初始化与常规 Ready）。 */
    private var initialized: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: ChromeEvent): ChromeState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            ChromeEvent.Toggle -> onToggle()
            ChromeEvent.Show -> onShow()
            ChromeEvent.Hide -> onHide()
            is ChromeEvent.ScheduleHide -> onScheduleHide(event.atMs, event.delayMs)
            is ChromeEvent.Tick -> onTick(event.nowMs)
            is ChromeEvent.Suppress -> onSuppress(event.on)
            ChromeEvent.Reset -> onReset()
        }
    }

    private fun onToggle(): ChromeState {
        if (state.suppressed) return rejectSuppressed()
        state = state.copy(
            topVisible = !state.topVisible,
            bottomVisible = !state.bottomVisible,
        )
        markAccepted()
        return state
    }

    private fun onShow(): ChromeState {
        if (state.suppressed) return rejectSuppressed()
        state = state.copy(topVisible = true, bottomVisible = true)
        markAccepted()
        return state
    }

    private fun onHide(): ChromeState {
        if (state.suppressed) return rejectSuppressed()
        if (!state.topVisible && !state.bottomVisible) {
            // 判据⑤：已隐状态下 Hide 幂等，状态不变，不重复计 autoHidden。
            lastMark = ChromeMark.IDEMPOTENT
            lastHint = "already-hidden"
            return state
        }
        state = state.copy(topVisible = false, bottomVisible = false)
        markAccepted()
        return state
    }

    private fun onScheduleHide(atMs: Long, delayMs: Long): ChromeState {
        if (atMs < 0 || delayMs < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = ChromeMark.INVALID
            lastHint = "invalid-schedule"
            stage = ChromeStage.Failed
            reason = "schedule moment or delay is negative"
            return state
        }
        val last = lastInteractionMs
        if (last != null && atMs - last < DEFER_WINDOW_MS) {
            // 判据④：距上次交互不足 800ms，不重复计时；顺延保留既有到期时刻。
            stats = stats.copy(deferredCount = stats.deferredCount + 1)
            lastMark = ChromeMark.DEFERRED
            lastHint = "deferred-within-window"
            stage = ChromeStage.Degraded
            initialized = true
            return state
        }
        state = state.copy(autoHideAtMs = atMs + delayMs)
        lastInteractionMs = atMs
        markAccepted()
        return state
    }

    private fun onTick(nowMs: Long): ChromeState {
        val due = state.autoHideAtMs
        if (due != null && nowMs >= due) {
            state = state.copy(
                topVisible = false,
                bottomVisible = false,
                autoHideAtMs = null,
            )
            stats = stats.copy(autoHiddenCount = stats.autoHiddenCount + 1)
            lastMark = ChromeMark.AUTO_HIDDEN
            lastHint = null
            lastInteractionMs = nowMs
            initialized = true
            refreshStage()
            return state
        }
        lastMark = ChromeMark.PLAIN
        lastHint = null
        lastInteractionMs = nowMs
        initialized = true
        refreshStage()
        return state
    }

    private fun onSuppress(on: Boolean): ChromeState {
        state = state.copy(suppressed = on)
        lastMark = if (on) ChromeMark.SUPPRESSED else ChromeMark.PLAIN
        lastHint = null
        initialized = true
        refreshStage()
        return state
    }

    private fun onReset(): ChromeState {
        state = ChromeState(topVisible = true, bottomVisible = true, autoHideAtMs = null, suppressed = false)
        lastInteractionMs = null
        initialized = false
        stage = ChromeStage.Empty
        reason = null
        lastMark = ChromeMark.PLAIN
        lastHint = null
        return state
    }

    /** 压制期内拒收：状态不变，累计拒数与压制拦截数。 */
    private fun rejectSuppressed(): ChromeState {
        stats = stats.copy(
            rejectedCount = stats.rejectedCount + 1,
            suppressedCount = stats.suppressedCount + 1,
        )
        lastMark = ChromeMark.SUPPRESSED
        lastHint = "suppressed"
        return state
    }

    /** 接受一条用户显隐动作：落常规标记、刷新状态。 */
    private fun markAccepted() {
        lastMark = ChromeMark.PLAIN
        lastHint = null
        initialized = true
        refreshStage()
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == ChromeStage.Failed) return
        stage = when {
            deferredCount() > 0 -> ChromeStage.Degraded
            !initialized -> ChromeStage.Empty
            else -> ChromeStage.Ready
        }
    }

    private fun deferredCount(): Int = stats.deferredCount

    companion object {
        /** 顺延窗口：距上次交互不足该毫秒数的排期不重复计时。 */
        const val DEFER_WINDOW_MS: Long = 800L
    }
}
