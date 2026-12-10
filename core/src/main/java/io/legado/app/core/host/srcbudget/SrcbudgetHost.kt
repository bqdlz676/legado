package io.legado.app.core.host.srcbudget

/**
 * 书源预算状态机（纯 JVM，不联网不解析 HTML；事件进结论出）。
 * 为什么这样做：复杂度折算与超阈判定收口在本类，壳层只交规则列表、不就地改结论；
 * 纯 JVM 口径，不读系统钟、不依赖平台类型。
 * 判据：① 单项分 = 字段×1 + 选择器×2 ② 字段>8 / 选择器>12 记超出项
 * ③ 单项超限或总分>20 落 Degraded ④ 负值判 Failed ⑤ 总分随最新一批刷新 ⑥ 四态。
 */
class SrcbudgetHost {

    private companion object {
        const val FIELD_WEIGHT = 1
        const val SELECTOR_WEIGHT = 2
        const val FIELD_LIMIT = 8
        const val SELECTOR_LIMIT = 12
        const val BUDGET_LIMIT = 20
    }

    var state: BudgetState = BudgetState(emptyList(), 0, 0L)
        private set
    var stage: SrcbudgetStage = SrcbudgetStage.Empty
        private set
    var reason: String = ""
        private set
    var lastMark: SrcbudgetMark = SrcbudgetMark.PLAIN
        private set
    var stats: SrcbudgetStats = SrcbudgetStats.Empty
        private set

    private var entries: List<BudgetEntry> = emptyList()
    private var totalScore: Int = 0
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: SrcbudgetEvent): BudgetState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is SrcbudgetEvent.Assess -> onAssess(event.rules, event.nowMs)
            is SrcbudgetEvent.Reset -> onReset()
        }
    }

    private fun onAssess(rules: List<BudgetRule>, nowMs: Long): BudgetState {
        if (stage == SrcbudgetStage.Failed) return reject()
        for (rule in rules) {
            if (rule.fieldCount < 0 || rule.selectorCount < 0) {
                fail("计数为负：fields=${rule.fieldCount}, selectors=${rule.selectorCount}")
                return publish(nowMs)
            }
        }
        val assessed = rules.mapIndexed { index, rule ->
            val score = rule.fieldCount * FIELD_WEIGHT + rule.selectorCount * SELECTOR_WEIGHT
            val exceeded = mutableListOf<String>()
            if (rule.fieldCount > FIELD_LIMIT) exceeded.add("fields")
            if (rule.selectorCount > SELECTOR_LIMIT) exceeded.add("selectors")
            BudgetEntry(index, rule.fieldCount, rule.selectorCount, score, exceeded.toList())
        }
        val total = assessed.sumOf { it.score }
        val over = assessed.count { it.exceeded.isNotEmpty() }
        entries = assessed
        totalScore = total
        if (over > 0) {
            degraded = true
            lastMark = SrcbudgetMark.OVER
        } else {
            lastMark = SrcbudgetMark.PLAIN
        }
        if (total > BUDGET_LIMIT) degraded = true
        stats = stats.copy(
            overCount = stats.overCount + over,
            totalScore = total,
            successCount = stats.successCount + 1,
        )
        refreshStage()
        return publish(nowMs)
    }

    private fun onReset(): BudgetState {
        entries = emptyList()
        totalScore = 0
        degraded = false
        reason = ""
        stage = SrcbudgetStage.Empty
        lastMark = SrcbudgetMark.PLAIN
        return publish(0L)
    }

    private fun refreshStage() {
        if (stage == SrcbudgetStage.Failed) return
        stage = when {
            entries.isEmpty() -> SrcbudgetStage.Empty
            degraded -> SrcbudgetStage.Degraded
            else -> SrcbudgetStage.Ready
        }
    }

    private fun reject(): BudgetState {
        lastMark = SrcbudgetMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish(state.nowMs)
    }

    private fun fail(cause: String) {
        reason = cause
        stage = SrcbudgetStage.Failed
        lastMark = SrcbudgetMark.FAILED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(nowMs: Long): BudgetState {
        state = BudgetState(entries, totalScore, nowMs)
        return state
    }
}
