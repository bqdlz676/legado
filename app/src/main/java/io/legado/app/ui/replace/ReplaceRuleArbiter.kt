package io.legado.app.ui.replace

/**
 * 替换规则冲突裁决与执行顺序纯函数（[ReplaceRuleConflictState] 五态 × [ReplaceRuleArbiterEvent] 两类）。
 *
 * 为什么存在：把「校验 → 剔除禁用 → 排序 → 区间比对 → 冲突记录 → 环替换标注」从 ViewModel 抽成无状态纯函数：
 * 同一输入两次调用结论逐字段一致（幂等）；不联网、不读时钟、不持有可变状态、不回写输入规则与正文，可在单测里逐分支推演。
 *
 * 〔裁决口径〕
 * - 禁用规则：整批剔除，不参与执行序、不参与冲突比对、不上报冲突；
 * - 匹配串空白：启用规则显式拒绝，落 [ReplaceRuleConflictState.Rejected] 原因 [RuleRejectReason.EMPTY_PATTERN]，不按字面串兜底；
 * - 规则数超 [ReplaceRuleArbiterLimits.MAX_RULE_COUNT]：落 [ReplaceRuleConflictState.Truncated]，记真实总数；
 * - 执行序：按规则序号升序，同序号按输入先后稳定排列；
 * - 区间重叠：跨规则命中区间相交即记冲突对，序号小者优先，冲突显式记录不静默丢弃；
 * - 环替换：A 替换串等于 B 匹配串且 B 替换串等于 A 匹配串，成对标注，成员不纳入执行序；
 * - 本件只做规则裁决与排序，不执行替换、不接渲染高亮（归 WB06）、不碰 Compose。
 */
object ReplaceRuleArbiter {

    /**
     * 裁决入口：纯函数，输入规则列表与比对正文，输出终端态；入参规则与正文不被修改。
     *
     * @param rules 待裁决规则列表（只读）
     * @param text 比对用正文（只读）
     * @return 无冲突 / 有冲突 / 拒绝 / 截断之一的终端态
     */
    fun arbitrate(rules: List<ReplaceRuleCandidate>, text: String): ReplaceRuleConflictState {
        if (rules.size > ReplaceRuleArbiterLimits.MAX_RULE_COUNT) {
            val retained = rules.take(ReplaceRuleArbiterLimits.MAX_RULE_COUNT)
            return ReplaceRuleConflictState.Truncated(
                totalCount = rules.size,
                retained = retained,
                executionOrder = orderOf(retained),
            )
        }
        val enabled = rules.filter { it.enabled }
        val invalid = enabled.firstOrNull { it.pattern.isBlank() }
        if (invalid != null) {
            return ReplaceRuleConflictState.Rejected(invalid, RuleRejectReason.EMPTY_PATTERN)
        }
        val ordered = sortStable(enabled)
        val cycles = detectCycles(ordered)
        val executable = ordered.filter { it.seq !in cycleMembers(cycles) }
        val hits = scanHits(executable, text)
        val conflicts = findConflicts(hits)
        return if (conflicts.isEmpty()) {
            ReplaceRuleConflictState.NoConflict(
                executionOrder = executable.map { it.seq },
                hits = hits,
                cycles = cycles,
            )
        } else {
            ReplaceRuleConflictState.Conflicted(
                executionOrder = executable.map { it.seq },
                conflicts = conflicts,
                cycles = cycles,
            )
        }
    }

    /**
     * 排序入口：纯函数，只做合法性校验与执行序排定，不展开命中区间比对。
     *
     * @param rules 待排序规则列表（只读）
     * @return 已排序 / 拒绝 / 截断之一的终端态
     */
    fun order(rules: List<ReplaceRuleCandidate>): ReplaceRuleConflictState {
        if (rules.size > ReplaceRuleArbiterLimits.MAX_RULE_COUNT) {
            val retained = rules.take(ReplaceRuleArbiterLimits.MAX_RULE_COUNT)
            return ReplaceRuleConflictState.Truncated(
                totalCount = rules.size,
                retained = retained,
                executionOrder = orderOf(retained),
            )
        }
        val enabled = rules.filter { it.enabled }
        val invalid = enabled.firstOrNull { it.pattern.isBlank() }
        if (invalid != null) {
            return ReplaceRuleConflictState.Rejected(invalid, RuleRejectReason.EMPTY_PATTERN)
        }
        val ordered = sortStable(enabled)
        return ReplaceRuleConflictState.Ordered(
            executionOrder = ordered.map { it.seq },
            retained = ordered,
        )
    }

    /**
     * 事件迁移：纯函数；提交事件当场裁决，重置事件回到空基线态，不保留上一批规则。
     *
     * @param state 当前状态
     * @param event 待处理事件
     * @return 迁移后的状态；纯函数，不修改入参状态对象
     */
    fun reduce(
        state: ReplaceRuleConflictState,
        event: ReplaceRuleArbiterEvent,
    ): ReplaceRuleConflictState = when (event) {
        is ReplaceRuleArbiterEvent.RulesSubmitted -> arbitrate(event.rules, event.text)
        ReplaceRuleArbiterEvent.Reset -> ReplaceRuleConflictState.NoConflict(
            executionOrder = emptyList(),
            hits = emptyList(),
            cycles = emptyList(),
        )
    }

    /** 稳定排序：序号升序，同序号保留输入先后（[sortedBy] 在 Kotlin 中为稳定排序）。 */
    private fun sortStable(rules: List<ReplaceRuleCandidate>): List<ReplaceRuleCandidate> =
        rules.sortedBy { it.seq }

    /** 保留规则的执行序：稳定排序后取序号列表。 */
    private fun orderOf(rules: List<ReplaceRuleCandidate>): List<Int> =
        sortStable(rules).map { it.seq }

    /** 环替换成员序号集合：成对环中两条规则均不执行。 */
    private fun cycleMembers(cycles: List<ReplaceRuleCycle>): Set<Int> =
        cycles.flatMap { listOf(it.firstSeq, it.secondSeq) }.toSet()

    /**
     * 成对环替换检测：A.replacement == B.pattern 且 B.replacement == A.pattern；
     * 无序对按输入下标 i<j 只记一次，不重复成对。
     */
    private fun detectCycles(rules: List<ReplaceRuleCandidate>): List<ReplaceRuleCycle> {
        val cycles = mutableListOf<ReplaceRuleCycle>()
        for (i in rules.indices) {
            for (j in i + 1 until rules.size) {
                val a = rules[i]
                val b = rules[j]
                if (a.replacement == b.pattern && b.replacement == a.pattern) {
                    cycles.add(
                        ReplaceRuleCycle(
                            firstSeq = a.seq,
                            secondSeq = b.seq,
                            firstPattern = a.pattern,
                            secondPattern = b.pattern,
                        ),
                    )
                }
            }
        }
        return cycles
    }

    /** 字面扫描：非重叠顺序命中，元字符按普通字符处理；空匹配串已在入口拒绝，此处不兜底。 */
    private fun scanHits(
        rules: List<ReplaceRuleCandidate>,
        text: String,
    ): List<RuleHitInterval> {
        val hits = mutableListOf<RuleHitInterval>()
        for (rule in rules) {
            var index = 0
            while (index <= text.length) {
                val start = text.indexOf(rule.pattern, index)
                if (start < 0) break
                val end = start + rule.pattern.length
                hits.add(RuleHitInterval(ruleSeq = rule.seq, start = start, end = end))
                index = end
            }
        }
        return hits
    }

    /** 跨规则区间两两比对：相交即记冲突对；同规则自身多段不构成规则间冲突。 */
    private fun findConflicts(hits: List<RuleHitInterval>): List<RuleConflict> {
        val conflicts = mutableListOf<RuleConflict>()
        for (i in hits.indices) {
            for (j in i + 1 until hits.size) {
                val a = hits[i]
                val b = hits[j]
                if (a.ruleSeq == b.ruleSeq) continue
                if (!overlaps(a, b)) continue
                val winner = if (a.ruleSeq <= b.ruleSeq) a else b
                val loser = if (a.ruleSeq <= b.ruleSeq) b else a
                conflicts.add(
                    RuleConflict(
                        winnerSeq = winner.ruleSeq,
                        loserSeq = loser.ruleSeq,
                        overlapStart = maxOf(a.start, b.start),
                        overlapEnd = minOf(a.end, b.end),
                    ),
                )
            }
        }
        return conflicts.sortedWith(compareBy({ it.winnerSeq }, { it.overlapStart }))
    }

    /** 区间相交判定：半开区间 [start, end) 相交当且仅当双方起点都小于对方终点。 */
    private fun overlaps(a: RuleHitInterval, b: RuleHitInterval): Boolean =
        a.start < b.end && b.start < a.end
}
