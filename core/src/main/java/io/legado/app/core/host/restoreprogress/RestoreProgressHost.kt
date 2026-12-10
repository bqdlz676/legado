package io.legado.app.core.host.restoreprogress

import io.legado.app.core.host.restoreprogress.RestoreProgressEvent
import io.legado.app.core.host.restoreprogress.RestoreProgressMark
import io.legado.app.core.host.restoreprogress.RestoreProgressStats
import io.legado.app.core.host.restoreprogress.RestoreState
import io.legado.app.core.host.restoreprogress.RestoreStep

/**
 * 恢复进度状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 判据①：[RestoreProgressEvent.StepDone] 推进到下一步，VERIFY 完成进收口态（percent=1.0）计 finished；
 * - 判据②：[RestoreProgressEvent.SetPercent] 钳到 [0,1]，小于当前值被拒计 rejected；
 * - 判据③：[RestoreProgressEvent.Fail] 记录 failure 并停在当前 step；[RestoreProgressEvent.Retry]
 *   次数 +1，≥3 后拒绝再试计 exhausted；
 * - 判据④：步骤顺序严格（每次只推一格）；Retry 后不重置 percent，进度单调不减；
 * - 判据⑤：[RestoreProgressEvent.Reset] 全清 retries=0；
 * - 判据⑥：五态 [RestoreStep] 如上；Degraded = 有 retries>0。
 *
 * 收口取舍：步骤顺序严格沿五态表每次推一格，不提供跳步事件；进度单调不减，回退被拒，Retry 只清失败标记不回退 percent；重试上限 3，达上限再试拒计 exhausted；越界进度钳到 [0,1] 并记 clamped，NaN 直接拒不参与比较；失败未处理前不允许推进，须先 Retry；degraded 由 retries>0 派生，Reset 回落。
 */
class RestoreProgressHost {

    private companion object {
        /** 步骤严格顺序；每次 StepDone 只沿此表走一格。 */
        val ORDER: List<RestoreStep> = RestoreStep.values().toList()

        /** 重试上限；达到上限后再试被拒计 exhausted。 */
        const val MAX_RETRIES: Int = 3
    }

    /** 当前进度快照（不可变，外部只读）。 */
    var state: RestoreState = RestoreState(RestoreStep.SCAN, 0f, null, 0)
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: RestoreProgressMark = RestoreProgressMark.PLAIN
        private set

    /** 降级标记：retries>0 即为 true；Reset 后回落。 */
    var degraded: Boolean = false
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: RestoreProgressStats = RestoreProgressStats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: RestoreProgressEvent): RestoreState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            RestoreProgressEvent.Begin -> onBegin()
            RestoreProgressEvent.StepDone -> onStepDone()
            is RestoreProgressEvent.SetPercent -> onSetPercent(event.v)
            is RestoreProgressEvent.Fail -> onFail(event.reason)
            RestoreProgressEvent.Retry -> onRetry()
            RestoreProgressEvent.Reset -> onReset()
        }
    }

    private fun onBegin(): RestoreState {
        applyRuntime(RestoreStep.SCAN, 0f, null, 0)
        lastMark = RestoreProgressMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        return state
    }

    private fun onStepDone(): RestoreState {
        if (state.failure != null) {
            // 判据③：失败未处理前不允许推进，须先 Retry。
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastMark = RestoreProgressMark.REJECTED
            return state
        }
        if (state.step == RestoreStep.VERIFY) {
            // 判据①：VERIFY 完成即收口，percent 落 1.0。
            applyRuntime(RestoreStep.VERIFY, 1f, null, state.retries)
            stats = stats.copy(finishedCount = stats.finishedCount + 1)
            lastMark = RestoreProgressMark.FINISHED
            return state
        }
        val index = ORDER.indexOf(state.step)
        val next = ORDER[index + 1]
        applyRuntime(next, state.percent, null, state.retries)
        lastMark = RestoreProgressMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        return state
    }

    private fun onSetPercent(v: Float): RestoreState {
        if (v.isNaN()) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = RestoreProgressMark.REJECTED
            return state
        }
        var clamped = false
        var target = v
        if (target < 0f) {
            target = 0f
            clamped = true
        }
        if (target > 1f) {
            target = 1f
            clamped = true
        }
        // 判据②④：进度单调不减，回退被拒；钳制后仍不低于当前值才接受。
        if (target < state.percent) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastMark = RestoreProgressMark.REJECTED
            return state
        }
        applyRuntime(state.step, target, state.failure, state.retries)
        if (clamped) {
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = RestoreProgressMark.CLAMPED
        } else {
            lastMark = RestoreProgressMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        return state
    }

    private fun onFail(reason: String): RestoreState {
        applyRuntime(state.step, state.percent, reason, state.retries)
        lastMark = RestoreProgressMark.PLAIN
        return state
    }

    private fun onRetry(): RestoreState {
        // 仅「无未处理失败且尚未进入重试轮次」时拒绝；一次 Retry 清失败标记后仍处于重试会话内，
        // 后续 Retry 继续累加次数，直到达到上限，避免连续重试被误挡回。
        if (state.failure == null && state.retries == 0) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastMark = RestoreProgressMark.REJECTED
            return state
        }
        if (state.retries >= MAX_RETRIES) {
            stats = stats.copy(exhaustedCount = stats.exhaustedCount + 1)
            lastMark = RestoreProgressMark.EXHAUSTED
            return state
        }
        val nextRetries = state.retries + 1
        // 判据④：Retry 只清失败标记，percent 原样保留，不回退进度。
        applyRuntime(state.step, state.percent, null, nextRetries)
        lastMark = RestoreProgressMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        return state
    }

    private fun onReset(): RestoreState {
        applyRuntime(RestoreStep.SCAN, 0f, null, 0)
        lastMark = RestoreProgressMark.PLAIN
        return state
    }

    /** 归约内部运行时状态；degraded 由 retries 派生（判据⑥）。 */
    private fun applyRuntime(step: RestoreStep, percent: Float, failure: String?, retries: Int) {
        state = RestoreState(step = step, percent = percent, failure = failure, retries = retries)
        degraded = retries > 0
    }
}
