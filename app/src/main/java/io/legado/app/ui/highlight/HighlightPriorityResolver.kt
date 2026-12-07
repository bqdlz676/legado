package io.legado.app.ui.highlight

/**
 * 高亮规则优先级裁决器：纯函数、零平台依赖，只做合法性校验、启用 / 作用域过滤与逐处裁决。
 *
 * 为什么存在：多条高亮规则在同一处文本同时命中时，必须把「高优先级生效 / 同优先级按显式策略 /
 * 未启用不参与 / 作用域不匹配不参与 / 非法输入带原因拒绝」收敛到一处可单测的纯逻辑；本对象不持有
 * 可变状态，同一输入重复调用逐字段一致（幂等），规则导入导出归 [HighlightRuleTransferMachine]，
 * 区间解析归 [HighlightSpanResolver]，标签归类归 [HighlightTagBinding]，本件均不越界承接。
 *
 * 裁决口径：
 *  - 优先级数值大者生效；同优先级按调用方显式传入的 [HighlightTieStrategy] 分档；
 *  - 未启用规则不参与裁决，也不计入被压制清单；作用域与命中处不匹配的规则不参与；
 *  - 规则键空白 / 重复、优先级非有限、作用域未知、策略缺失、超上限分别落对应拒绝态；
 *  - 输出逐处结果按生效规则键、再按处标识字典序稳定排列，确定序，不依赖 hash 遍历序。
 */
object HighlightPriorityResolver {

    /**
     * 按一轮规则集与命中集逐处裁决。
     *
     * @param rules 待裁规则；空集 / 空白键 / 重复键 / 非有限优先级 / 未知作用域 / 超上限依次拒绝。
     * @param sites 待裁命中处；作用域未知与超上限依次拒绝；处内命中键引用不到规则时跳过该键。
     * @param tieStrategy 同优先级并列策略；null 整轮拒绝，不在内部臆断默认档。
     * @return [HighlightPriorityState.Adjudicated] 或 [HighlightPriorityState.Rejected]。
     */
    fun resolve(
        rules: List<HighlightPriorityRule>,
        sites: List<HighlightPriorityHitSite>,
        tieStrategy: HighlightTieStrategy?,
    ): HighlightPriorityState {
        if (rules.isEmpty()) {
            return reject(HighlightPriorityRejectReason.EMPTY_RULE_SET, "规则集为空，无可参与裁决的规则")
        }
        if (rules.size > HighlightPriorityLimits.MAX_RULES) {
            return reject(
                HighlightPriorityRejectReason.RULE_SET_TOO_LARGE,
                "规则条数 ${rules.size} 超过上限 ${HighlightPriorityLimits.MAX_RULES}"
            )
        }
        val blankKey = rules.firstOrNull { it.key.isBlank() }
        if (blankKey != null) {
            return reject(HighlightPriorityRejectReason.EMPTY_RULE_KEY, "存在空白规则键：『${blankKey.key}』")
        }
        val duplicateKey = rules.groupingBy { it.key }.eachCount()
            .firstNotNullOfOrNull { (key, count) -> if (count > 1) key else null }
        if (duplicateKey != null) {
            return reject(HighlightPriorityRejectReason.DUPLICATE_RULE_KEY, "规则键重复：$duplicateKey")
        }
        val nonFinite = rules.firstOrNull { !it.priority.isFinite() }
        if (nonFinite != null) {
            return reject(
                HighlightPriorityRejectReason.NON_FINITE_PRIORITY,
                "规则 ${nonFinite.key} 优先级非有限：${nonFinite.priority}"
            )
        }
        val badScopeRule = rules.firstOrNull { HighlightPriorityScope.fromLabel(it.scope) == null }
        if (badScopeRule != null) {
            return reject(
                HighlightPriorityRejectReason.UNKNOWN_SCOPE,
                "规则 ${badScopeRule.key} 作用域未知：${badScopeRule.scope}"
            )
        }
        if (sites.size > HighlightPriorityLimits.MAX_CONFLICT_SITES) {
            return reject(
                HighlightPriorityRejectReason.TOO_MANY_CONFLICT_SITES,
                "命中处数 ${sites.size} 超过上限 ${HighlightPriorityLimits.MAX_CONFLICT_SITES}"
            )
        }
        val badScopeSite = sites.firstOrNull { HighlightPriorityScope.fromLabel(it.scope) == null }
        if (badScopeSite != null) {
            return reject(
                HighlightPriorityRejectReason.UNKNOWN_SCOPE,
                "命中处 ${badScopeSite.siteKey} 作用域未知：${badScopeSite.scope}"
            )
        }
        if (tieStrategy == null) {
            return reject(
                HighlightPriorityRejectReason.MISSING_TIE_STRATEGY,
                "未显式传入同优先级并列裁决策略"
            )
        }

        val ruleByKey = rules.associateBy { it.key }
        val ruleOrder = rules.mapIndexed { index, rule -> rule.key to index }.toMap()
        val outcomes = sites.map { site ->
            adjudicateSite(site, site.scope, ruleByKey, ruleOrder, tieStrategy)
        }
        val ordered = outcomes.sortedWith(
            compareBy({ it.effectiveRuleKey }, { it.siteKey })
        )
        val conflictSiteCount = ordered.count { it.suppressedRuleKeys.isNotEmpty() || it.tieReported }
        val hasTie = ordered.any { it.tieReported }
        return HighlightPriorityState.Adjudicated(
            outcomes = ordered,
            conflictSiteCount = conflictSiteCount,
            hasTie = hasTie,
        )
    }

    /**
     * 状态机归约：事件驱动状态迁移；规则集事件重新裁决，其余状态只读不回写。
     *
     * @param event 归一后的输入事件。
     * @param current 当前状态；本件裁决为纯函数终态，current 仅占位保留。
     */
    fun reduce(
        event: HighlightPriorityEvent,
        current: HighlightPriorityState,
    ): HighlightPriorityState = when (event) {
        is HighlightPriorityEvent.RulesetProvided ->
            resolve(event.rules, event.sites, event.tieStrategy)
    }

    /** 单处裁决：按启用位与作用域过滤参与者，再按优先级与并列策略定出生效规则。 */
    private fun adjudicateSite(
        site: HighlightPriorityHitSite,
        siteScopeLabel: String,
        ruleByKey: Map<String, HighlightPriorityRule>,
        ruleOrder: Map<String, Int>,
        tieStrategy: HighlightTieStrategy,
    ): HighlightPriorityOutcome {
        val siteScope = HighlightPriorityScope.fromLabel(siteScopeLabel)
        val participants = site.matchedRuleKeys
            .mapNotNull { ruleByKey[it] }
            .filter { it.enabled && HighlightPriorityScope.fromLabel(it.scope) == siteScope }
            .associateBy { it.key }
            .values
            .sortedBy { ruleOrder[it.key] ?: Int.MAX_VALUE }

        if (participants.isEmpty()) {
            return HighlightPriorityOutcome(
                siteKey = site.siteKey,
                effectiveRuleKey = "",
                suppressedRuleKeys = emptyList(),
                tieRuleKeys = emptyList(),
                tieReported = false,
            )
        }

        val topPriority = participants.maxOf { it.priority }
        val top = participants.filter { it.priority == topPriority }
        val lower = participants.filter { it.priority < topPriority }

        if (top.size == 1) {
            val winner = top.first()
            val suppressed = (lower + top.drop(1)).map { it.key }.sorted()
            return HighlightPriorityOutcome(
                siteKey = site.siteKey,
                effectiveRuleKey = winner.key,
                suppressedRuleKeys = suppressed,
                tieRuleKeys = emptyList(),
                tieReported = false,
            )
        }

        return when (tieStrategy) {
            HighlightTieStrategy.LAST_WINS -> {
                val winner = top.last()
                val suppressed = (lower + top.filterNot { it.key == winner.key }).map { it.key }.sorted()
                HighlightPriorityOutcome(
                    siteKey = site.siteKey,
                    effectiveRuleKey = winner.key,
                    suppressedRuleKeys = suppressed,
                    tieRuleKeys = emptyList(),
                    tieReported = false,
                )
            }

            HighlightTieStrategy.FIRST_WINS -> {
                val winner = top.first()
                val suppressed = (lower + top.filterNot { it.key == winner.key }).map { it.key }.sorted()
                HighlightPriorityOutcome(
                    siteKey = site.siteKey,
                    effectiveRuleKey = winner.key,
                    suppressedRuleKeys = suppressed,
                    tieRuleKeys = emptyList(),
                    tieReported = false,
                )
            }

            HighlightTieStrategy.TIE_REPORT -> {
                val tieKeys = top.map { it.key }.sorted()
                HighlightPriorityOutcome(
                    siteKey = site.siteKey,
                    effectiveRuleKey = "",
                    suppressedRuleKeys = lower.map { it.key }.sorted(),
                    tieRuleKeys = tieKeys,
                    tieReported = true,
                )
            }
        }
    }

    /** 拒绝态工厂：集中携带原因码与人读明细，不在裁决器各处手写构造。 */
    private fun reject(
        reason: HighlightPriorityRejectReason,
        detail: String,
    ): HighlightPriorityState.Rejected = HighlightPriorityState.Rejected(reason, detail)
}
