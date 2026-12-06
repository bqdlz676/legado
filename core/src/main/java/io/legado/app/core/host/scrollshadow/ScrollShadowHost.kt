package io.legado.app.core.host.scrollshadow

import io.legado.app.core.host.scrollshadow.ScrollShadowEvent
import io.legado.app.core.host.scrollshadow.ScrollShadowStats
import io.legado.app.core.host.scrollshadow.ScrollState
import io.legado.app.core.host.scrollshadow.ShadowEdge
import io.legado.app.core.host.scrollshadow.ShadowMark
import io.legado.app.core.host.scrollshadow.ShadowStage
import kotlin.math.min

/**
 * 滚动投影状态机迁移器（纯 JVM，可单测）。
 *
 * 职责：接收 [ScrollShadowEvent]，依据本包冻结的迁移规则产出下一个 [ScrollState] 与显式
 * [ShadowStage]。视觉侧不得就地改状态，只能发事件；本包不读系统时钟。
 *
 * 迁移要点（对应派单判据）：
 * - 判据①：maxOffset ≤ 0 时所有强度恒 0，且 ScrollTo 计 rejected；
 * - 判据②：offset 钳到 [0, maxOffset]，越界计 clamped；
 * - 判据③：top = min(1, offset/120)，bottom = min(1, (maxOffset−offset)/120)，均在 [0,1]；
 * - 判据④：Nudge 后越界计 clamped 且不越出区间；
 * - 判据⑤：maxOffset 变化时 offset 按比例重映射，计 remapped；
 * - 判据⑥：Ready 常规；Degraded 有 clamped / remapped；Empty 未设 max；Failed 保留位。
 */
class ScrollShadowHost {

    /** 当前滚动快照（不可变，外部只读）。 */
    var state: ScrollState = ScrollState(offset = 0f, maxOffset = 0f, edge = ShadowEdge(0f, 0f))
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShadowStage = ShadowStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShadowMark = ShadowMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ScrollShadowStats = ScrollShadowStats.Empty
        private set

    /** 是否出现过 clamped / remapped；一旦出现持续保持 Degraded。 */
    private var degradedSeen: Boolean = false

    /** 事件入口；事件总数无条件累计。 */
    fun dispatch(event: ScrollShadowEvent): ScrollState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ScrollShadowEvent.SetMax -> onSetMax(event.max)
            is ScrollShadowEvent.ScrollTo -> onScrollTo(event.offset)
            is ScrollShadowEvent.Nudge -> onNudge(event.delta)
            is ScrollShadowEvent.Reset -> onReset()
        }
    }

    private fun onSetMax(max: Float): ScrollState {
        val oldMax = state.maxOffset
        val newMax = if (max > 0f) max else 0f

        // 判据⑤：上限在两个正值之间变化时，offset 按比例重映射，计 remapped。
        var nextOffset = state.offset
        var remapped = false
        if (oldMax > 0f && newMax > 0f && oldMax != newMax) {
            nextOffset = (state.offset / oldMax) * newMax
            remapped = true
            degradedSeen = true
        } else if (newMax <= 0f) {
            nextOffset = 0f
        }
        if (nextOffset > newMax) {
            nextOffset = newMax
        }

        state = ScrollState(offset = nextOffset, maxOffset = newMax, edge = edgeFor(newMax, nextOffset))
        lastMark = if (remapped) ShadowMark.REMAPPED else ShadowMark.PLAIN
        stats = stats.copy(remappedCount = stats.remappedCount + if (remapped) 1 else 0)
        refreshStage()
        return state
    }

    private fun onScrollTo(offset: Float): ScrollState {
        // 判据①：maxOffset ≤ 0 时所有强度恒 0，ScrollTo 计 rejected。
        if (state.maxOffset <= 0f) {
            lastMark = ShadowMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            refreshStage()
            return state
        }
        val next = offset.coerceIn(0f, state.maxOffset)
        val clamped = offset < 0f || offset > state.maxOffset
        applyOffset(next, clamped, ShadowMark.CLAMPED)
        refreshStage()
        return state
    }

    private fun onNudge(delta: Float): ScrollState {
        // 判据①：未设 max 时增量滚动同样驳回，强度保持恒 0。
        if (state.maxOffset <= 0f) {
            lastMark = ShadowMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            refreshStage()
            return state
        }
        val raw = state.offset + delta
        val next = raw.coerceIn(0f, state.maxOffset)
        // 判据④：Nudge 后越界计 clamped，且结果不越出区间。
        val clamped = raw < 0f || raw > state.maxOffset
        applyOffset(next, clamped, ShadowMark.CLAMPED)
        refreshStage()
        return state
    }

    private fun onReset(): ScrollState {
        state = ScrollState(offset = 0f, maxOffset = 0f, edge = ShadowEdge(0f, 0f))
        lastMark = ShadowMark.PLAIN
        refreshStage()
        return state
    }

    /** 写入新偏移；越界标记累计到统计与降级态。 */
    private fun applyOffset(next: Float, clamped: Boolean, clampMark: ShadowMark) {
        if (clamped) {
            degradedSeen = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        state = state.copy(offset = next, edge = edgeFor(state.maxOffset, next))
        lastMark = if (clamped) clampMark else ShadowMark.PLAIN
    }

    /** 判据③：按偏移算双边强度；max ≤ 0 时强度恒 0。 */
    private fun edgeFor(max: Float, offset: Float): ShadowEdge {
        if (max <= 0f) {
            return ShadowEdge(0f, 0f)
        }
        val top = min(1f, offset / SHADOW_SPAN)
        val bottom = min(1f, (max - offset) / SHADOW_SPAN)
        return ShadowEdge(top = top, bottom = bottom)
    }

    /** 按布局状态与降级标记落四态；统计累计值不在复位时清零。 */
    private fun refreshStage() {
        stage = when {
            state.maxOffset <= 0f -> ShadowStage.Empty
            degradedSeen -> ShadowStage.Degraded
            else -> ShadowStage.Ready
        }
    }

    companion object {
        /** 判据③：阴影从 0 升到满强度所需的偏移跨度（像素）。 */
        const val SHADOW_SPAN: Float = 120f
    }
}
