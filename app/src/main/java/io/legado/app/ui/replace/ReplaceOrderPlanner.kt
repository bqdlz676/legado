package io.legado.app.ui.replace

/**
 * 替换规则执行顺序纯函数规划器：合法性校验 → 依赖建边 → 成环检测 → 依赖优先于优先级的拓扑排序。
 *
 * 为什么存在：把规则排序从 ViewModel 抽成无状态纯函数——同一输入两次调用结论逐字段一致（幂等）；
 * 不联网、不读时钟、不持有可变状态、不回写输入规则，可在单测里逐分支推演。
 *
 * 〔排序口径〕
 * - 无依赖规则：优先级降序，同优先级按键名字典序稳定排列；
 * - 显式依赖：前置必须排在被依赖者之前，依赖优先于优先级——即便被依赖者优先级更高，也不得越过前置；
 * - 成环：整批拒绝并回传环内键序列，不静默跳环边、不部分放行；
 * - 重复键 / 悬空依赖 / 自环 / 超上限 / 优先级越界：整批拒绝，带原因码与涉事键。
 *
 * 〔纯度边界〕本件只排执行序与捞依赖环；不编译正则、不执行正文替换、不改写文本（归内核
 * `core/rule/CleanRuleMatcher.kt`），不接渲染高亮、持久化与 Compose。命中区间冲突归
 * [ReplaceRuleArbiter]，跨章批量切块归 [ReplaceBatchPlanner]，本件不引用其符号。
 */
object ReplaceOrderPlanner {

    /**
     * 规划入口：纯函数，输入规则列表，输出已排序 / 拒绝之一的终端态；入参规则不被修改。
     *
     * @param rules 待排序规则列表（只读）
     * @return [ReplaceOrderState.Sorted]（执行序 + 每步因由）或 [ReplaceOrderState.Rejected]（原因码 + 涉事键 / 环序列）
     */
    fun plan(rules: List<ReplaceOrderRule>): ReplaceOrderState {
        val overLimit = rejectIfCountExceeded(rules)
        if (overLimit != null) return overLimit

        val duplicate = rejectIfDuplicateKey(rules)
        if (duplicate != null) return duplicate

        val illegalPriority = rejectIfPriorityIllegal(rules)
        if (illegalPriority != null) return illegalPriority

        val missing = rejectIfMissingPredecessor(rules)
        if (missing != null) return missing

        val selfLoop = rejectIfSelfLoop(rules)
        if (selfLoop != null) return selfLoop

        val cycle = findCycle(rules)
        if (cycle != null) {
            return ReplaceOrderState.Rejected(
                reason = ReplaceOrderRejectReason.DEPENDENCY_CYCLE,
                detail = "前置依赖存在有向环：${cycle.joinToString(" → ")}，整批拒绝，不部分放行",
                cycle = cycle,
            )
        }

        return ReplaceOrderState.Sorted(steps = topoSort(rules))
    }

    /**
     * 事件迁移：纯函数；提交事件当场规划，重置事件回到空基线态，不保留上一批规则。
     *
     * @param state 当前状态
     * @param event 待处理事件
     * @return 迁移后的状态；纯函数，不修改入参状态对象
     */
    fun reduce(
        state: ReplaceOrderState,
        event: ReplaceOrderEvent,
    ): ReplaceOrderState = when (event) {
        is ReplaceOrderEvent.RulesSubmitted -> plan(event.rules)
        ReplaceOrderEvent.Reset -> ReplaceOrderState.Sorted(emptyList())
    }

    /** 条数超上限即整批拒绝；空集不触发本闸，由排序出口给空序。 */
    private fun rejectIfCountExceeded(rules: List<ReplaceOrderRule>): ReplaceOrderState.Rejected? {
        if (rules.size <= ReplaceOrderLimits.MAX_RULE_COUNT) return null
        return ReplaceOrderState.Rejected(
            reason = ReplaceOrderRejectReason.RULE_COUNT_EXCEEDED,
            detail = "规则数 ${rules.size} 超上限 ${ReplaceOrderLimits.MAX_RULE_COUNT}，整批拒绝",
        )
    }

    /** 重复键：按输入顺序找首个第二次出现的键；身份不唯一，不继续后续校验。 */
    private fun rejectIfDuplicateKey(rules: List<ReplaceOrderRule>): ReplaceOrderState.Rejected? {
        val seen = HashSet<String>()
        for (rule in rules) {
            if (!seen.add(rule.key)) {
                return ReplaceOrderState.Rejected(
                    reason = ReplaceOrderRejectReason.DUPLICATE_KEY,
                    detail = "规则键「${rule.key}」重复出现，整批拒绝",
                    offendingKey = rule.key,
                )
            }
        }
        return null
    }

    /** 优先级越界：按输入顺序找首个不在 [ReplaceOrderLimits.MIN_PRIORITY, MAX_PRIORITY] 内的键。 */
    private fun rejectIfPriorityIllegal(rules: List<ReplaceOrderRule>): ReplaceOrderState.Rejected? {
        for (rule in rules) {
            if (rule.priority < ReplaceOrderLimits.MIN_PRIORITY ||
                rule.priority > ReplaceOrderLimits.MAX_PRIORITY
            ) {
                return ReplaceOrderState.Rejected(
                    reason = ReplaceOrderRejectReason.ILLEGAL_PRIORITY,
                    detail = "规则「${rule.key}」优先级 ${rule.priority} 越界" +
                        "（合法区间 ${ReplaceOrderLimits.MIN_PRIORITY}..${ReplaceOrderLimits.MAX_PRIORITY}）",
                    offendingKey = rule.key,
                )
            }
        }
        return null
    }

    /** 悬空依赖：前置键不在本批键集合内；按规则输入顺序、前置键名字典序定位首个命中。 */
    private fun rejectIfMissingPredecessor(rules: List<ReplaceOrderRule>): ReplaceOrderState.Rejected? {
        val keys = rules.map { it.key }.toSet()
        for (rule in rules) {
            val missing = rule.predecessors.sorted().firstOrNull { it !in keys }
            if (missing != null) {
                return ReplaceOrderState.Rejected(
                    reason = ReplaceOrderRejectReason.MISSING_PREDECESSOR,
                    detail = "规则「${rule.key}」的前置依赖「$missing」不在本批规则键集合内",
                    offendingKey = rule.key,
                )
            }
        }
        return null
    }

    /** 自环：规则把自己声明为自己的前置依赖；自环单独成码，不并入通用成环拒绝。 */
    private fun rejectIfSelfLoop(rules: List<ReplaceOrderRule>): ReplaceOrderState.Rejected? {
        for (rule in rules) {
            if (rule.key in rule.predecessors) {
                return ReplaceOrderState.Rejected(
                    reason = ReplaceOrderRejectReason.SELF_LOOP,
                    detail = "规则「${rule.key}」依赖自身，构成自环",
                    offendingKey = rule.key,
                )
            }
        }
        return null
    }

    /**
     * 有向环提取：沿「前置 → 被依赖者」边 DFS，命中灰色节点时从栈中截出环段；
     * 环序列首尾不重复列起点，按键稳定遍历，同一输入提取结果确定。
     */
    private fun findCycle(rules: List<ReplaceOrderRule>): List<String>? {
        val preds = rules.associate { it.key to it.predecessors }
        val color = HashMap<String, Int>()
        val stack = mutableListOf<String>()
        val position = HashMap<String, Int>()
        for (start in rules.map { it.key }.sorted()) {
            val hit = dfsCycle(start, preds, color, stack, position)
            if (hit != null) return hit
        }
        return null
    }

    /** 环探测递归步：0 未访问 / 1 在栈中 / 2 已收口；回边命中即截栈为环段。 */
    private fun dfsCycle(
        node: String,
        preds: Map<String, Set<String>>,
        color: HashMap<String, Int>,
        stack: MutableList<String>,
        position: HashMap<String, Int>,
    ): List<String>? {
        color[node] = 1
        position[node] = stack.size
        stack.add(node)
        for (pred in preds[node].orEmpty().sorted()) {
            when (color[pred] ?: 0) {
                0 -> {
                    val hit = dfsCycle(pred, preds, color, stack, position)
                    if (hit != null) return hit
                }
                1 -> {
                    val from = position[pred]!!
                    return stack.subList(from, stack.size).toList()
                }
            }
        }
        stack.removeAt(stack.size - 1)
        color[node] = 2
        return null
    }

    /**
     * Kahn 拓扑排序：每轮从入度归零的可选项里，按优先级降序、同优先级按键名升序取一步；
     * 依赖边保证前置先出队，优先级只在同批可选项之间仲裁，结果不依赖哈希遍历序。
     */
    private fun topoSort(rules: List<ReplaceOrderRule>): List<ReplaceOrderStep> {
        val byKey = rules.associateBy { it.key }
        val remaining = LinkedHashMap<String, ReplaceOrderRule>()
        rules.forEach { remaining[it.key] = it }
        val inDegree = rules.associate { it.key to it.predecessors.size }.toMutableMap()
        val dependents = HashMap<String, MutableList<String>>()
        rules.forEach { rule ->
            rule.predecessors.forEach { pred ->
                dependents.getOrPut(pred) { mutableListOf() }.add(rule.key)
            }
        }

        val steps = mutableListOf<ReplaceOrderStep>()
        while (remaining.isNotEmpty()) {
            val available = remaining.keys.filter { inDegree[it] == 0 }
            if (available.isEmpty()) break // 环已在入口拒绝，此处兜底不产生部分放行
            val picked = available.sortedWith(
                compareByDescending<String> { byKey[it]!!.priority }.thenBy { it },
            ).first()
            val rule = remaining.remove(picked)!!
            steps.add(ReplaceOrderStep(key = picked, reason = reasonOf(rule)))
            dependents[picked].orEmpty().forEach { dep ->
                inDegree[dep] = inDegree[dep]!! - 1
            }
        }
        return steps
    }

    /** 落位因由：有前置依赖记被前序提升（前置键字典序稳定）；无依赖记被优先级决定。 */
    private fun reasonOf(rule: ReplaceOrderRule): ReplaceOrderReason =
        if (rule.predecessors.isEmpty()) {
            ReplaceOrderReason.DecidedByPriority(rule.priority)
        } else {
            ReplaceOrderReason.PromotedByPredecessor(rule.predecessors.sorted())
        }
}
