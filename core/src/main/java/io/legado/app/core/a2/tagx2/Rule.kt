package io.legado.app.core.a2.tagx2

/** 规则支路：同一条目可被一条或多条规则同时命中。 */
enum class RuleType {

    /** 正则支路：pattern 编译为表达式，按包含匹配。 */
    REGEX,

    /** 包含支路：pattern 作为子串出现在待匹配文本中即命中。 */
    CONTAINS,

    /** 前缀支路：待匹配文本以 pattern 开头即命中。 */
    PREFIX,
}

/**
 * 标签规则纯数据快照。
 *
 * @param id 规则标识；同标签多规则并列时按它区分出处
 * @param tag 命中后挂到条目上的标签
 * @param type 匹配支路
 * @param pattern 模式串；正则支路为表达式，其余为字面量
 * @param weight 命中权重，越大越靠前；本层不规定取值区间，只按数值降序排列
 */
data class TagRule(
    val id: String,
    val tag: String,
    val type: RuleType,
    val pattern: String,
    val weight: Double,
)

/** 规则校验结论：有效规则与非法规则互斥；非法规则留原因跳过，不进匹配序列。 */
sealed interface RuleStatus {

    /** 规则可用：模式已通过支路校验。 */
    data class Valid(val rule: TagRule) : RuleStatus

    /**
     * 规则非法：不参与匹配。
     *
     * @param rule 原始规则，保留备查，便于上层回写修正
     * @param reason 非法原因（正则编译失败 / 模式空白等）；只留结论字符串，不抛异常到内核边界
     */
    data class Invalid(val rule: TagRule, val reason: String) : RuleStatus
}

/**
 * 规则集合分类结论：非空集与空集互斥；空集显式标 EmptyRule，不出空壳有效列表。
 */
sealed interface RuleSet {

    /**
     * 非空规则集。
     *
     * @param valid 通过校验、可参与匹配的规则
     * @param invalid 校验失败被跳过的规则；逐条留痕供统计
     */
    data class NonEmpty(val valid: List<TagRule>, val invalid: List<RuleStatus.Invalid>) : RuleSet

    /** 输入规则列表为空：没有任何支路可匹配，调用方据此走空集口径。 */
    data object EmptyRule : RuleSet
}

/**
 * 标签规则校验与匹配器。
 *
 * 为什么校验与匹配分开：非法正则若留到匹配时才炸，一次批量匹配会被单条坏规则打断；
 * 先把规则编译校验成有效 / 非法两份清单，匹配期只遍历有效规则，坏规则既不参与命中
 * 也不会让批量流程中断。
 *
 * 不死循环口径：正则只在 [validate] 阶段编译一次，[match] 复用编译结果；匹配用
 * containsMatchIn 向前扫描，不写回看式回溯表达式，内核层不构造可能爆回溯的量词嵌套。
 */
object TagRules {

    /**
     * 校验单条规则。
     *
     * 正则支路编译失败（括号不配平、量词越界等）判 Invalid；空白模式在任何支路都
     * 无法产生有区分度的命中，同判 Invalid。
     */
    fun validate(rule: TagRule): RuleStatus {
        if (rule.pattern.isBlank()) {
            return RuleStatus.Invalid(rule, "pattern 空白")
        }
        if (rule.type == RuleType.REGEX) {
            return try {
                Regex(rule.pattern)
                RuleStatus.Valid(rule)
            } catch (e: RuntimeException) {
                RuleStatus.Invalid(rule, "正则编译失败：${e::class.simpleName}")
            }
        }
        return RuleStatus.Valid(rule)
    }

    /**
     * 对一条已校验规则做匹配；非法规则不应进入本方法，调用方只传 Valid 清单。
     *
     * @param rule 有效规则
     * @param text 待匹配文本（书名 / 作者拼接后的归一文本）
     */
    fun match(rule: TagRule, text: String): Boolean = when (rule.type) {
        RuleType.REGEX -> Regex(rule.pattern).containsMatchIn(text)
        RuleType.CONTAINS -> rule.pattern in text
        RuleType.PREFIX -> text.startsWith(rule.pattern)
    }

    /**
     * 整批规则分类：空列表标 EmptyRule；非空则逐条校验，拆成 valid / invalid 两份。
     *
     * 为什么保留 invalid 清单而不是直接丢弃：统计层要数非法规则条数，装配端要能回写
     * 修正；丢弃后这两类信息都无处可查。
     */
    fun classify(rules: List<TagRule>): RuleSet {
        if (rules.isEmpty()) {
            return RuleSet.EmptyRule
        }
        val valid = mutableListOf<TagRule>()
        val invalid = mutableListOf<RuleStatus.Invalid>()
        for (rule in rules) {
            when (val status = validate(rule)) {
                is RuleStatus.Valid -> valid.add(status.rule)
                is RuleStatus.Invalid -> invalid.add(status)
            }
        }
        return RuleSet.NonEmpty(valid = valid, invalid = invalid)
    }
}
