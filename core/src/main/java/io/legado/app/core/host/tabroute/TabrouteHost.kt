package io.legado.app.core.host.tabroute

/**
 * D25 导航三 Tab 路由切换状态机迁移器（纯 JVM 纯数据，可单测；不读系统钟、不做 IO、无协程）。
 *
 * 判定口径：
 * - 合法 Tab 序号域 [0, 2]；当前序号 / 请求序号越界、栈深为负或超限，一律落 Failed（INVALID），
 *   不做夹紧、不静默修正；Failed 后事件拒收，栈深保持原值。
 * - 同 Tab 重复点击：允许，栈深不变，不复原滚动位置（SAME_TAB）。
 * - 跨 Tab：允许，栈深加一，进入目标 Tab 需复原其留存滚动位置（CROSS_TAB）。
 * - 跨 Tab 后栈深超过 [DEGRADED_DEPTH] 记 Degraded：仍允许切换，但提示壳层裁剪历史栈。
 * - nowMs 仅由事件携带透传，Host 自身不取系统时钟。
 */
class TabrouteHost {

    private companion object {
        const val TAB_COUNT = 3
        const val MIN_DEPTH = 0
        const val MAX_DEPTH = 100_000
        const val DEGRADED_DEPTH = 16
    }

    /** 当前切换结论快照（不可变，外部只读）。 */
    var state: TabrouteDecision = TabrouteDecision(
        current = 0,
        requested = 0,
        fromDepth = 0,
        toDepth = 0,
        allowed = false,
        restoreScroll = false,
        mark = TabrouteMark.INVALID,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: TabrouteStage = TabrouteStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串，无 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: TabrouteMark = TabrouteMark.INVALID
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: TabrouteStats = TabrouteStats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: TabrouteEvent): TabrouteDecision {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is TabrouteEvent.Inspect -> onInspect(event)
            TabrouteEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: TabrouteEvent.Inspect): TabrouteDecision {
        if (stage is TabrouteStage.Failed) {
            reject()
            return state
        }
        if (e.depth < MIN_DEPTH || e.depth > MAX_DEPTH) {
            fail("栈深非法：depth=${e.depth}")
            return state
        }
        if (e.current < 0 || e.current >= TAB_COUNT) {
            fail("当前 Tab 序号越界：current=${e.current}")
            return state
        }
        if (e.requested < 0 || e.requested >= TAB_COUNT) {
            fail("请求 Tab 序号越界：requested=${e.requested}")
            return state
        }
        return when {
            e.current == e.requested -> onSameTab(e)
            else -> onCrossTab(e)
        }
    }

    private fun onSameTab(e: TabrouteEvent.Inspect): TabrouteDecision {
        val decision = TabrouteDecision(
            current = e.current,
            requested = e.requested,
            fromDepth = e.depth,
            toDepth = e.depth,
            allowed = true,
            restoreScroll = false,
            mark = TabrouteMark.SAME_TAB,
        )
        state = decision
        stage = TabrouteStage.Ready
        lastMark = TabrouteMark.SAME_TAB
        reason = ""
        stats = stats.copy(sameCount = stats.sameCount + 1)
        return decision
    }

    private fun onCrossTab(e: TabrouteEvent.Inspect): TabrouteDecision {
        val nextDepth = e.depth + 1
        val decision = TabrouteDecision(
            current = e.current,
            requested = e.requested,
            fromDepth = e.depth,
            toDepth = nextDepth,
            allowed = true,
            restoreScroll = true,
            mark = TabrouteMark.CROSS_TAB,
        )
        state = decision
        lastMark = TabrouteMark.CROSS_TAB
        reason = ""
        stats = stats.copy(crossCount = stats.crossCount + 1)
        if (nextDepth > DEGRADED_DEPTH) {
            stage = TabrouteStage.Degraded
            stats = stats.copy(degradedCount = stats.degradedCount + 1)
        } else {
            stage = TabrouteStage.Ready
        }
        return decision
    }

    private fun onReset(): TabrouteDecision {
        state = TabrouteDecision(
            current = 0,
            requested = 0,
            fromDepth = 0,
            toDepth = 0,
            allowed = false,
            restoreScroll = false,
            mark = TabrouteMark.INVALID,
        )
        stage = TabrouteStage.Empty
        reason = ""
        lastMark = TabrouteMark.INVALID
        return state
    }

    private fun reject() {
        lastMark = TabrouteMark.INVALID
        stats = stats.copy(
            rejectedCount = stats.rejectedCount + 1,
            invalidCount = stats.invalidCount + 1,
        )
    }

    private fun fail(reason: String) {
        this.reason = reason
        stage = TabrouteStage.Failed
        lastMark = TabrouteMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }
}
