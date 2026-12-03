package io.legado.app.ui.replace

/**
 * 替换规则链纯函数执行器：前置闸校验 → 按序串行应用 → 逐条留痕；命中后是否短路由开关决定。
 *
 * 为什么存在：把规则链应用从 ViewModel 抽成无状态纯函数——同一输入两次调用结论逐字段一致（幂等）；
 * 不联网、不读时钟、不持有可变状态、不回写入参规则与源串，可在单测里逐分支推演。
 *
 * 〔应用口径〕
 * - 规则按入参顺序逐条作用于当前文本；前序规则改完的文本供后序规则继续扫；
 * - 字面匹配 / 字面替换：匹配串元字符按普通字符处理，不接入 `java.util.regex`；
 * - 短路开关开启时，某规则命中后链在此中断，后段规则不再应用；开关关闭时跑完整链；
 * - 非法模式 / 空模式 / 结果超长 / 串行次数超限：整链拒绝，不返回已完成部分、不部分放行。
 *
 * 〔纯度边界〕本件只跑规则链与留痕；不编译正则、不持久化、不接视图与 Compose。
 * 命中区间冲突裁决归 [ReplaceRuleArbiter]，跨章批量切块归 [ReplaceBatchPlanner]，本件不引用其符号。
 */
object ReplaceChainRunner {

    /**
     * 执行入口：纯函数，输入源串、规则列表、结果上限、短路开关，输出已应用 / 空源 / 拒绝之一的终端态；
     * 入参不被修改。
     *
     * @param source 待处理源串
     * @param rules 规则列表（只读），顺序即应用顺序
     * @param maxResultLength 结果长度上限（字符计，含本值）
     * @param shortCircuit 短路开关：`true` 命中后中断后续规则；`false` 跑完整链
     * @return [ReplaceChainState.Applied]（结果串 + 留痕）/ [ReplaceChainState.EmptySource] /
     *   [ReplaceChainState.Rejected]
     */
    fun run(
        source: String,
        rules: List<ReplaceChainRule>,
        maxResultLength: Int,
        shortCircuit: Boolean,
    ): ReplaceChainState {
        if (rules.isEmpty()) {
            return ReplaceChainState.Rejected(
                reason = ReplaceChainRejectReason.EMPTY_RULE_LIST,
                detail = "规则列表为空，无可执行的替换动作",
                offendingRuleIndex = -1,
                offendingPattern = "",
            )
        }
        if (rules.size > ReplaceChainLimits.MAX_RULE_APPLICATIONS) {
            return ReplaceChainState.Rejected(
                reason = ReplaceChainRejectReason.SERIAL_COUNT_EXCEEDED,
                detail = "规则条数 ${rules.size} 超过串行次数上限 " +
                    "${ReplaceChainLimits.MAX_RULE_APPLICATIONS}",
                offendingRuleIndex = -1,
                offendingPattern = "",
            )
        }
        if (source.isEmpty()) {
            return ReplaceChainState.EmptySource("源串为空，无可匹配文本，原样回传")
        }

        val invalid = findInvalidRule(rules)
        if (invalid != null) return invalid

        var current = source
        val traces = ArrayList<ReplaceChainTrace>()
        var shortCircuited = false

        for ((index, rule) in rules.withIndex()) {
            val hitCount = countOccurrences(current, rule.pattern)
            val lengthBefore = current.length
            val next = if (hitCount == 0) {
                current
            } else {
                literalReplace(current, rule.pattern, rule.replacement)
            }
            val lengthAfter = next.length
            if (lengthAfter > maxResultLength) {
                return ReplaceChainState.Rejected(
                    reason = ReplaceChainRejectReason.RESULT_TOO_LONG,
                    detail = "规则 $index 替换后长度 $lengthAfter 超过结果上限 $maxResultLength，整链拒绝",
                    offendingRuleIndex = index,
                    offendingPattern = rule.pattern,
                )
            }
            val stoppedHere = shortCircuit && hitCount > 0
            traces.add(
                ReplaceChainTrace(
                    ruleIndex = index,
                    pattern = rule.pattern,
                    hitCount = hitCount,
                    lengthBefore = lengthBefore,
                    lengthAfter = lengthAfter,
                    stoppedHere = stoppedHere,
                ),
            )
            current = next
            if (stoppedHere) {
                shortCircuited = true
                break
            }
        }

        return ReplaceChainState.Applied(
            result = current,
            traces = traces.toList(),
            shortCircuited = shortCircuited,
        )
    }

    /**
     * 事件迁移：纯函数；提交事件当场执行链，重置事件回到空基线态，不保留上一轮文本与规则。
     *
     * @param state 当前状态
     * @param event 待处理事件
     * @return 迁移后的状态；纯函数，不修改入参状态对象
     */
    fun reduce(
        state: ReplaceChainState,
        event: ReplaceChainEvent,
    ): ReplaceChainState = when (event) {
        is ReplaceChainEvent.ChainSubmitted -> run(
            source = event.source,
            rules = event.rules,
            maxResultLength = event.maxResultLength,
            shortCircuit = event.shortCircuit,
        )
        ReplaceChainEvent.Reset -> ReplaceChainState.Applied(
            result = "",
            traces = emptyList(),
            shortCircuited = false,
        )
    }

    /** 前置校验遍：按规则序找首个空模式 / 非法模式；返回拒绝态，全合法返回 `null`。 */
    private fun findInvalidRule(rules: List<ReplaceChainRule>): ReplaceChainState.Rejected? {
        for ((index, rule) in rules.withIndex()) {
            if (rule.pattern.isEmpty()) {
                return ReplaceChainState.Rejected(
                    reason = ReplaceChainRejectReason.EMPTY_PATTERN,
                    detail = "规则 $index 匹配串为空，空匹配会造成空匹配死循环",
                    offendingRuleIndex = index,
                    offendingPattern = rule.pattern,
                )
            }
            val invalidReason = patternInvalidReason(rule.pattern)
            if (invalidReason != null) {
                return ReplaceChainState.Rejected(
                    reason = ReplaceChainRejectReason.INVALID_PATTERN,
                    detail = "规则 $index 模式非法：$invalidReason",
                    offendingRuleIndex = index,
                    offendingPattern = rule.pattern,
                )
            }
        }
        return null
    }

    /**
     * 模式字符串前置合法性校验：不以反斜杠结尾；圆括号 / 方括号 / 花括号配对。
     * 转义字符不计入配对；返回非法人读原因，合法返回 `null`。不接入正则引擎，不在此编译模式。
     */
    private fun patternInvalidReason(pattern: String): String? {
        if (pattern.endsWith("\\")) {
            return "模式以反斜杠结尾"
        }
        var paren = 0
        var bracket = 0
        var brace = 0
        var escaped = false
        for (c in pattern) {
            if (escaped) {
                escaped = false
                continue
            }
            when (c) {
                '\\' -> escaped = true
                '(' -> paren++
                ')' -> paren--
                '[' -> bracket++
                ']' -> bracket--
                '{' -> brace++
                '}' -> brace--
            }
            if (paren < 0 || bracket < 0 || brace < 0) {
                return "括号不配对"
            }
        }
        if (paren != 0 || bracket != 0 || brace != 0) {
            return "括号不配对"
        }
        return null
    }

    /** 字面命中处数：`indexOf` 循环计数；空目标由前置闸拦截，此处不进入。 */
    private fun countOccurrences(text: String, target: String): Int {
        var count = 0
        var cursor = 0
        var index = text.indexOf(target, cursor)
        while (index >= 0) {
            count++
            cursor = index + target.length
            index = text.indexOf(target, cursor)
        }
        return count
    }

    /** 字面替换：逐段拼接未命中段与替换串；不走正则，元字符按普通字符。 */
    private fun literalReplace(text: String, target: String, replacement: String): String {
        val buffer = StringBuilder()
        var cursor = 0
        var index = text.indexOf(target, cursor)
        while (index >= 0) {
            buffer.append(text, cursor, index)
            buffer.append(replacement)
            cursor = index + target.length
            index = text.indexOf(target, cursor)
        }
        buffer.append(text, cursor, text.length)
        return buffer.toString()
    }
}
