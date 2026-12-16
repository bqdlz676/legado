package io.legado.app.core.text.layout.cache

/**
 * 预算待淘汰条目快照：LRU 序（最旧在前），供预算决策挑选受害者。
 *
 * @property ref 页引用。
 * @property lines 该页估算占用行数。
 */
data class BudgetEntry(val ref: PageRef, val lines: Int)

/** 被逐出条目回执：引用与行数一并上报，便于统计记账与调试回放。 */
data class EvictedEntry(val ref: PageRef, val lines: Int)

/**
 * 预算裁决结果（sealed：放行 / 单页超限，两类边界都显式带标记，不用 null 兜底）。
 */
sealed interface BudgetVerdict {

    /**
     * 放行：候选页可入缓存。
     *
     * @property totalLines 放入后缓存估算占用行数。
     * @property evicted 为腾出空间按 LRU 逐出的条目；未逐出为空表。
     */
    data class Admit(val totalLines: Int, val evicted: List<EvictedEntry>) : BudgetVerdict

    /**
     * 单页超限：该页自身行数已超过整份缓存预算，不入库，仅带标记回执。
     *
     * @property ref 超限页引用。
     * @property pageLines 该页估算行数。
     */
    data class RejectOversize(val ref: PageRef, val pageLines: Int) : BudgetVerdict
}

/**
 * 行数预算守卫：按 maxLines 累加估算占用，超预算按 LRU 逐出。
 *
 * 口径：预算单位是行数（不是字节）；候选页自身行数 > 预算时直接拒收入库并标 oversize；
 * 候选可放入时，从最旧条目开始逐页逐出，直到预计占用回到预算内，逐出清单随回执上报。
 * 本件纯决策：不持有缓存状态，条目快照由调用方按 LRU 序传入，逐出动作由接线层执行。
 *
 * @param maxLines 缓存总行数预算；0 = 不允许入库；负数在构造期判非法（配置错误显式失败）。
 */
class BudgetGuard(private val maxLines: Int) {

    init {
        require(maxLines >= 0) { "maxLines 不能为负：$maxLines" }
    }

    /**
     * 裁决候选页能否入库。
     *
     * @param candidate 候选页引用。
     * @param candidateLines 候选页估算行数，须 ≥ 0。
     * @param entries 当前缓存条目，LRU 序（最旧在前）。
     */
    fun admit(
        candidate: PageRef,
        candidateLines: Int,
        entries: List<BudgetEntry>,
    ): BudgetVerdict {
        require(candidateLines >= 0) { "candidateLines 不能为负：$candidateLines" }
        if (candidateLines > maxLines) {
            return BudgetVerdict.RejectOversize(candidate, candidateLines)
        }
        if (maxLines == 0) {
            return BudgetVerdict.RejectOversize(candidate, candidateLines)
        }

        var projected = entries.sumOf { it.lines } + candidateLines
        val evicted = mutableListOf<EvictedEntry>()
        val queue = ArrayDeque(entries)

        while (projected > maxLines && queue.isNotEmpty()) {
            val victim = queue.removeFirst()
            projected -= victim.lines
            evicted += EvictedEntry(victim.ref, victim.lines)
        }

        return if (projected <= maxLines) {
            BudgetVerdict.Admit(projected, evicted)
        } else {
            // 队列已空仍超预算：候选单页本就 ≤ maxLines，走到这里说明快照行数记账有误，
            // 按超限显式回执，不静默入库。
            BudgetVerdict.RejectOversize(candidate, candidateLines)
        }
    }
}
