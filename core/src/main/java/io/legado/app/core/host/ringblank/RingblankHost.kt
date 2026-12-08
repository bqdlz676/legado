package io.legado.app.core.host.ringblank

import io.legado.app.core.host.ringblank.BlankCause
import io.legado.app.core.host.ringblank.BlankState
import io.legado.app.core.host.ringblank.RingblankEvent
import io.legado.app.core.host.ringblank.RingblankMark
import io.legado.app.core.host.ringblank.RingblankStage
import io.legado.app.core.host.ringblank.RingblankStats

/**
 * 环上空态状态机迁移器（纯 JVM，可单测；不读系统钟，nowMs 由壳层传入）。
 *
 * 迁移要点：
 * - 未加载：归 [BlankCause.NotLoaded]，落 Empty，给等待加载建议；
 * - 已加载但进度为 0：归 [BlankCause.ZeroProgress]，落 Empty，给开卷建议；
 * - 进度越过总长：归 [BlankCause.BeyondTotal]，落 Degraded，给核对来源建议；
 * - 其余为正常阅读态：归因 Normal，不展示空态文案；
 * - 进度 / 总长为负记 INVALID 并夹紧到 0。
 */
class RingblankHost {

    /** 当前空态快照（不可变，外部只读）。 */
    var state: BlankState = emptyState()
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: RingblankStage = RingblankStage.Empty
        private set

    /** Failed / Degraded 携带的原因；常规态为空串，不用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: RingblankMark = RingblankMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: RingblankStats = RingblankStats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: RingblankEvent): BlankState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is RingblankEvent.Evaluate -> onEvaluate(
                progress = event.progress,
                total = event.total,
                loaded = event.loaded,
                nowMs = event.nowMs,
            )
            RingblankEvent.Reset -> onReset()
            is RingblankEvent.DataMissing -> onDataMissing(event.reason)
        }
    }

    private fun onEvaluate(progress: Int, total: Int, loaded: Boolean, nowMs: Long): BlankState {
        if (!loaded) {
            state = BlankState(
                cause = BlankCause.NotLoaded,
                copyKey = COPY_NOT_LOADED,
                suggestionKey = SUGGEST_WAIT_LOAD,
                shown = true,
            )
            stage = RingblankStage.Empty
            reason = ""
            lastMark = RingblankMark.PLAIN
            stats = stats.copy(
                successCount = stats.successCount + 1,
                notLoadedCount = stats.notLoadedCount + 1,
            )
            return state
        }
        var invalid = false
        var p = progress
        var t = total
        if (p < 0) {
            p = 0
            invalid = true
        }
        if (t < 0) {
            t = 0
            invalid = true
        }
        val cause: BlankCause
        val copyKey: String
        val suggestionKey: String
        val shown: Boolean
        when {
            t <= 0 && p <= 0 -> {
                cause = BlankCause.ZeroProgress
                copyKey = COPY_ZERO_PROGRESS
                suggestionKey = SUGGEST_OPEN_FIRST
                shown = true
            }
            p > t -> {
                cause = BlankCause.BeyondTotal
                copyKey = COPY_BEYOND_TOTAL
                suggestionKey = SUGGEST_RECHECK_SOURCE
                shown = true
            }
            p <= 0 -> {
                cause = BlankCause.ZeroProgress
                copyKey = COPY_ZERO_PROGRESS
                suggestionKey = SUGGEST_OPEN_FIRST
                shown = true
            }
            else -> {
                cause = BlankCause.Normal
                copyKey = ""
                suggestionKey = ""
                shown = false
            }
        }
        state = BlankState(cause = cause, copyKey = copyKey, suggestionKey = suggestionKey, shown = shown)
        reason = ""
        stage = when (cause) {
            BlankCause.Normal -> RingblankStage.Ready
            BlankCause.BeyondTotal -> RingblankStage.Degraded
            BlankCause.ZeroProgress, BlankCause.NotLoaded -> RingblankStage.Empty
        }
        lastMark = if (invalid) RingblankMark.INVALID else RingblankMark.PLAIN
        stats = when (cause) {
            BlankCause.ZeroProgress -> stats.copy(successCount = stats.successCount + 1, zeroCount = stats.zeroCount + 1)
            BlankCause.BeyondTotal -> stats.copy(successCount = stats.successCount + 1, beyondCount = stats.beyondCount + 1)
            BlankCause.Normal -> stats.copy(successCount = stats.successCount + 1, normalCount = stats.normalCount + 1)
            BlankCause.NotLoaded -> stats
        }
        if (invalid) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
        }
        return state
    }

    private fun onReset(): BlankState {
        state = emptyState()
        stage = RingblankStage.Empty
        reason = ""
        lastMark = RingblankMark.PLAIN
        return state
    }

    private fun onDataMissing(reason: String): BlankState {
        this.reason = reason
        stage = RingblankStage.Failed
        lastMark = RingblankMark.INVALID
        return state
    }

    companion object {
        private const val COPY_ZERO_PROGRESS: String = "blank.ring.zero_progress"
        private const val COPY_NOT_LOADED: String = "blank.ring.not_loaded"
        private const val COPY_BEYOND_TOTAL: String = "blank.ring.beyond_total"

        private const val SUGGEST_OPEN_FIRST: String = "suggestion.ring.open_first"
        private const val SUGGEST_WAIT_LOAD: String = "suggestion.ring.wait_load"
        private const val SUGGEST_RECHECK_SOURCE: String = "suggestion.ring.recheck_source"

        private fun emptyState(): BlankState = BlankState(
            cause = BlankCause.Normal,
            copyKey = "",
            suggestionKey = "",
            shown = false,
        )
    }
}
