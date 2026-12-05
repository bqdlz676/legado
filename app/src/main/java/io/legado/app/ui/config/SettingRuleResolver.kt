package io.legado.app.ui.config

/**
 * 设置项互斥与依赖联动判定器（纯 JVM 对象，无 android / androidx 依赖，可直接跑单测）。
 *
 * 〔固定判定序·前序命中即拒绝，不再后移相位〕
 *  1. 规则集为空 → [SettingRuleReject.Empty]；
 *  2. 规则条数超过 [SettingRuleTokens.MAX_RULE_COUNT] → [SettingRuleReject.TooMany]；
 *  3. 结构畸形（互斥组不足两人 / 空白键 / 依赖边自指）→ [SettingRuleReject.Malformed]；
 *  4. 键重复（组内重复成员 / 跨组同成员 / 同触发器多目标 / 重复依赖边）→ [SettingRuleReject.DuplicateKey]；
 *  5. 依赖目标未在规则集中声明 → [SettingRuleReject.MissingTarget]；
 *  6. 依赖边构成回环 → [SettingRuleReject.Cycle]；
 *  7. 运行期冲突：互斥组多方同开 → [SettingRuleReject.Conflict]；依赖边触发器开而目标关 →
 *     [SettingRuleReject.DependencyBroken]；
 *  8. 以上全部通过 → [SettingRuleOutcome.Accepted]，附带依赖传递闭包。
 *
 * 〔边界口径〕本件不读 SharedPreferences、不写渲染层；当前开关状态由调用方以 [current] 传入。
 * 规则集之外的键不进入开启 / 关闭集，也不参与闭包；不补默认值、不静默截断、不返回 null。
 */
object SettingRuleResolver {

    /**
     * 对一份规则声明与当前开关状态做完整判定。
     *
     * @param rules 规则声明序列；空集、超上限、重复、成环等均走封闭拒绝态。
     * @param current 键到开关态的映射；缺省视为关闭（不等于开启）。
     * @return [SettingRuleOutcome.Accepted] 或 [SettingRuleOutcome.Rejected]，二者互斥。
     */
    fun resolve(rules: List<SettingRule>, current: Map<String, Boolean>): SettingRuleOutcome {
        if (rules.isEmpty()) {
            return SettingRuleOutcome.Rejected(SettingRuleReject.Empty)
        }
        if (rules.size > SettingRuleTokens.MAX_RULE_COUNT) {
            return SettingRuleOutcome.Rejected(
                SettingRuleReject.TooMany(rules.size, SettingRuleTokens.MAX_RULE_COUNT),
            )
        }

        validateStructure(rules)?.let { return SettingRuleOutcome.Rejected(it) }

        val declarations = collectDeclarations(rules)
        val triggerTarget = declarations.edges ?: return SettingRuleOutcome.Rejected(declarations.reject!!)

        val missing = findMissingTarget(rules, triggerTarget)
        missing?.let { return SettingRuleOutcome.Rejected(it) }

        findCycle(triggerTarget)?.let { path ->
            return SettingRuleOutcome.Rejected(SettingRuleReject.Cycle(path))
        }

        return judgeRuntime(rules, triggerTarget, current)
    }

    /** 结构畸形扫描结果：合法为 null；否则带畸形位置说明。 */
    private fun validateStructure(rules: List<SettingRule>): SettingRuleReject? {
        rules.forEachIndexed { index, rule ->
            when (rule) {
                is SettingMutualRule -> {
                    if (rule.keys.size < 2) {
                        return SettingRuleReject.Malformed("互斥组 #$index 成员不足两人：${rule.keys}")
                    }
                    rule.keys.forEach { key ->
                        if (key.isBlank()) {
                            return SettingRuleReject.Malformed("互斥组 #$index 存在空白键")
                        }
                    }
                }
                is SettingDependencyRule -> {
                    if (rule.trigger.isBlank() || rule.dependsOn.isBlank()) {
                        return SettingRuleReject.Malformed("依赖边 #$index 存在空白键：${rule.trigger} → ${rule.dependsOn}")
                    }
                    if (rule.trigger == rule.dependsOn) {
                        return SettingRuleReject.Malformed("依赖边 #$index 自指：${rule.trigger}")
                    }
                }
            }
        }
        return null
    }

    /** 规则声明登记结果：合法时 [edges] 为触发器 → 目标映射；命中重复时 [reject] 带重复键。 */
    private class DeclarationResult(
        val edges: Map<String, String>?,
        val reject: SettingRuleReject?,
    )

    /** 重复登记：互斥成员跨组 / 组内重复、触发器重复（含同边重复声明）一律拒绝。 */
    private fun collectDeclarations(rules: List<SettingRule>): DeclarationResult {
        val mutualMembers = mutableMapOf<String, Int>()
        rules.forEachIndexed { index, rule ->
            if (rule is SettingMutualRule) {
                val seenInGroup = mutableSetOf<String>()
                rule.keys.forEach { key ->
                    if (!seenInGroup.add(key)) {
                        return DeclarationResult(null, SettingRuleReject.DuplicateKey(key))
                    }
                    val prior = mutualMembers.putIfAbsent(key, index)
                    if (prior != null) {
                        return DeclarationResult(null, SettingRuleReject.DuplicateKey(key))
                    }
                }
            }
        }
        val triggerTarget = mutableMapOf<String, String>()
        rules.forEach { rule ->
            if (rule is SettingDependencyRule) {
                val prior = triggerTarget.put(rule.trigger, rule.dependsOn)
                if (prior != null) {
                    return DeclarationResult(null, SettingRuleReject.DuplicateKey(rule.trigger))
                }
            }
        }
        return DeclarationResult(triggerTarget, null)
    }

    /** 目标存在性：被依赖键必须在规则集中作为互斥成员或依赖触发器出现。 */
    private fun findMissingTarget(
        rules: List<SettingRule>,
        triggerTarget: Map<String, String>,
    ): SettingRuleReject.MissingTarget? {
        val declaredKeys = mutableSetOf<String>()
        declaredKeys.addAll(triggerTarget.keys)
        rules.forEach { rule ->
            when (rule) {
                is SettingMutualRule -> declaredKeys.addAll(rule.keys)
                is SettingDependencyRule -> declaredKeys.add(rule.dependsOn)
            }
        }
        rules.forEach { rule ->
            if (rule is SettingDependencyRule && rule.dependsOn !in declaredKeys) {
                return SettingRuleReject.MissingTarget(rule.trigger, rule.dependsOn)
            }
        }
        return null
    }

    /** 运行期约束：互斥组至多一开；依赖边开启时目标必须开启。通过后给接受态与闭包。 */
    private fun judgeRuntime(
        rules: List<SettingRule>,
        triggerTarget: Map<String, String>,
        current: Map<String, Boolean>,
    ): SettingRuleOutcome {
        rules.forEach { rule ->
            when (rule) {
                is SettingMutualRule -> {
                    val onKeys = rule.keys.filter { current[it] == true }
                    if (onKeys.size >= 2) {
                        return SettingRuleOutcome.Rejected(SettingRuleReject.Conflict(onKeys))
                    }
                }
                is SettingDependencyRule -> {
                    if (current[rule.trigger] == true && current[rule.dependsOn] != true) {
                        return SettingRuleOutcome.Rejected(
                            SettingRuleReject.DependencyBroken(rule.trigger, rule.dependsOn),
                        )
                    }
                }
            }
        }

        val declaredKeys = mutableSetOf<String>()
        declaredKeys.addAll(triggerTarget.keys)
        rules.forEach { rule ->
            when (rule) {
                is SettingMutualRule -> declaredKeys.addAll(rule.keys)
                is SettingDependencyRule -> declaredKeys.add(rule.dependsOn)
            }
        }
        val enabled = declaredKeys.filter { current[it] == true }.toSet()
        val requiredOn = closure(enabled, triggerTarget)
        val disabled = declaredKeys.filter { current[it] != true }.toSet()
        return SettingRuleOutcome.Accepted(enabled, requiredOn, disabled)
    }

    /** DFS 三色成环检测：命中灰节点时回栈拼出环路径，首尾同键。 */
    private fun findCycle(edges: Map<String, String>): List<String>? {
        val color = mutableMapOf<String, Int>()
        val stack = mutableListOf<String>()

        fun dfs(node: String): List<String>? {
            color[node] = 1
            stack.add(node)
            val next = edges[node]
            if (next != null) {
                when (color[next] ?: 0) {
                    1 -> {
                        val start = stack.indexOf(next)
                        return stack.subList(start, stack.size) + next
                    }
                    0 -> dfs(next)?.let { return it }
                }
            }
            stack.removeAt(stack.size - 1)
            color[node] = 2
            return null
        }

        for (node in edges.keys) {
            if (color[node] ?: 0 == 0) dfs(node)?.let { return it }
        }
        return null
    }

    /** 依赖边传递闭包：从开启集沿边可达的全部键（含起点自身）。 */
    private fun closure(start: Set<String>, edges: Map<String, String>): Set<String> {
        val reached = LinkedHashSet(start)
        val queue = ArrayDeque(start)
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            val next = edges[current]
            if (next != null && reached.add(next)) queue.add(next)
        }
        return reached
    }
}
