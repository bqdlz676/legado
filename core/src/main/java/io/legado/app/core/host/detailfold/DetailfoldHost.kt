package io.legado.app.core.host.detailfold

/**
 * 段落折叠迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 预算双向钳到 [1, 200]，越界计 clamped。
 * - ② visible = min(total, budget)。
 * - ③ folded 恒等于 total - visible，闭合不重不漏。
 * - ④ expandThreshold 即当前预算；可见段达预算且仍有折叠段时展示「展开更多」。
 * - ⑤ Expand 把可见段放回段落总数，折叠段清零。
 * - ⑥ 四态 Ready / Degraded / Empty / Failed 封闭。
 *
 * Host 不持有可变 UI 类型；折叠为纯整数运算，不依赖随机源。
 */
class DetailfoldHost {

    private companion object {
        /** 预算下限（判据①）。 */
        const val BUDGET_MIN = 1

        /** 预算上限（判据①）。 */
        const val BUDGET_MAX = 200

        /** 初始默认预算。 */
        const val DEFAULT_BUDGET = 20
    }

    /** 当前折叠快照（不可变，外部只读）；变更只能经 dispatch 写入，避免快照被旁路改乱。 */
    var state: FoldSnapshot = FoldSnapshot(
        total = 0,
        budget = DEFAULT_BUDGET,
        visible = 0,
        folded = 0,
        expandThreshold = DEFAULT_BUDGET,
    )
        private set

    /** 宿主显式四态：Ready/Degraded/Empty/Failed 落位固定，渲染层按态取弱化提示，不反推快照字段。 */
    var stage: DetailfoldStage = DetailfoldStage.Empty
        private set

    /** 最近一次事件的处置标记；标记与阶段分开，便于壳层按事件类型单独打点而不依赖当前阶段。 */
    var lastMark: DetailfoldMark = DetailfoldMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: DetailfoldStats = DetailfoldStats.Empty
        private set

    /** 段落总数。 */
    private var total: Int = 0

    /** 可见预算。 */
    private var budget: Int = DEFAULT_BUDGET

    /** 当前可见段数。 */
    private var visible: Int = 0

    /** 当前折叠段数。 */
    private var folded: Int = 0

    /** 降级置位：出现过钳制即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: DetailfoldEvent): FoldSnapshot {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is DetailfoldEvent.SetParagraphs -> onSetParagraphs(event.total, event.budget)
            is DetailfoldEvent.Expand -> onExpand()
            is DetailfoldEvent.Reset -> onReset()
        }
    }

    private fun onSetParagraphs(rawTotal: Int, rawBudget: Int): FoldSnapshot {
        if (stage is DetailfoldStage.Failed) {
            return reject()
        }
        if (rawTotal < 0) {
            return reject()
        }
        val clampedBudget = rawBudget.coerceIn(BUDGET_MIN, BUDGET_MAX)
        val clamped = clampedBudget != rawBudget
        total = rawTotal
        budget = clampedBudget
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = DetailfoldMark.CLAMPED
        } else {
            lastMark = DetailfoldMark.PLAIN
        }
        recompute()
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onExpand(): FoldSnapshot {
        if (stage is DetailfoldStage.Failed) {
            return reject()
        }
        if (total == 0) {
            return reject()
        }
        visible = total
        folded = 0
        lastMark = DetailfoldMark.EXPANDED
        stats = stats.copy(
            expandedCount = stats.expandedCount + 1,
            successCount = stats.successCount + 1,
        )
        refreshStage()
        return publish()
    }

    private fun onReset(): FoldSnapshot {
        total = 0
        budget = DEFAULT_BUDGET
        visible = 0
        folded = 0
        degraded = false
        stage = DetailfoldStage.Empty
        lastMark = DetailfoldMark.PLAIN
        return publish()
    }

    /** 按总数与预算重算：可见取小，折叠为差额（判据②③）。 */
    private fun recompute() {
        visible = if (total < budget) total else budget
        folded = total - visible
    }

    private fun refreshStage() {
        stage = when {
            total == 0 -> DetailfoldStage.Empty
            degraded -> DetailfoldStage.Degraded
            else -> DetailfoldStage.Ready
        }
    }

    private fun reject(): FoldSnapshot {
        lastMark = DetailfoldMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): FoldSnapshot {
        state = FoldSnapshot(
            total = total,
            budget = budget,
            visible = visible,
            folded = folded,
            expandThreshold = budget,
        )
        stats = stats.copy(foldedCount = folded)
        return state
    }
}
