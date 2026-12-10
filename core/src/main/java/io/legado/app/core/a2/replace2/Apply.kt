package io.legado.app.core.a2.replace2

/**
 * 替换回执。
 *
 * @param original 替换前原文；被清空时仍原样保留，供上层回写与留痕
 * @param after 替换后文本；[emptied] 为 true 时回退为 [original]，不向下游交付空块
 * @param appliedRuleCount 实际产生过命中的规则条数
 * @param hitCount 累计被替换的匹配片段数（多条规则逐段累加）
 * @param invalidCount 校验失败被跳过的规则条数
 * @param emptied 替换结果为空白、已回退保留原文的标记
 */
data class ApplyOutcome(
    val original: String,
    val after: String,
    val appliedRuleCount: Int,
    val hitCount: Int,
    val invalidCount: Int,
    val emptied: Boolean,
)

/**
 * 顺序链式替换器。
 *
 * 为什么按规则列表顺序链式执行：后一条规则看到的是前一条替换后的文本，与阅读链路里
 * 「先清洗噪声、再规范标点」的既定次序一致；乱序会让依赖中间态的规则失配。
 *
 * 清空保护：整条链跑完若结果成了空白，说明规则把正文删空了（常见于过宽的删词正则），
 * 此时不交付空块，回退原文并标 emptied 留痕；删空决策交上层复核，内核层不静默丢内容。
 */
object Replacer {

    /**
     * 对一段文本按规则链做替换。
     *
     * @param text 待替换原文；空串直接原样返回，不进入规则遍历
     * @param rules 规则列表；非法正则在本方法内跳过并计入 invalidCount
     * @param scope 当前文本段作用域；仅 ALL 规则与同作用域规则参与本链
     */
    fun apply(text: String, rules: List<ReplaceRule>, scope: RuleScope = RuleScope.ALL): ApplyOutcome {
        if (text.isEmpty()) {
            return ApplyOutcome(text, text, appliedRuleCount = 0, hitCount = 0, invalidCount = 0, emptied = false)
        }

        var current = text
        var appliedRuleCount = 0
        var hitCount = 0
        var invalidCount = 0

        for (rule in rules) {
            if (!appliesTo(rule.scope, scope)) continue
            when (val status = ReplaceRules.validate(rule)) {
                is RuleStatus.Invalid -> invalidCount++
                is RuleStatus.Valid -> {
                    val regex = Regex(status.rule.pattern)
                    val matches = regex.findAll(current).count { it.value.isNotEmpty() }
                    if (matches > 0) {
                        appliedRuleCount++
                        hitCount += matches
                        current = regex.replace(current, status.rule.replacement)
                    }
                }
            }
        }

        val emptied = text.isNotBlank() && current.isBlank()
        val after = if (emptied) text else current
        return ApplyOutcome(
            original = text,
            after = after,
            appliedRuleCount = appliedRuleCount,
            hitCount = hitCount,
            invalidCount = invalidCount,
            emptied = emptied,
        )
    }

    /** 作用域匹配：ALL 段全量适用，其余只在同段生效。 */
    private fun appliesTo(ruleScope: RuleScope, current: RuleScope): Boolean =
        ruleScope == RuleScope.ALL || ruleScope == current
}
