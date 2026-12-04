package io.legado.app.core.a2.replace2

/** 规则作用域：规则只在对应文本段上生效，ALL 段全量适用。 */
enum class RuleScope {

    /** 全文段：标题与正文都适用。 */
    ALL,

    /** 标题段：仅书名 / 章节标题适用。 */
    TITLE,

    /** 正文段：仅章节正文适用。 */
    CONTENT,
}

/**
 * 替换规则纯数据快照。
 *
 * @param pattern 正则表达式；空白或编译失败判 invalid，跳过不进替换序列
 * @param replacement 替换串；可含正则反向引用，本层不校验引用编号
 * @param scope 生效作用域；由应用层按当前文本段筛选
 */
data class ReplaceRule(
    val pattern: String,
    val replacement: String,
    val scope: RuleScope,
)

/** 规则校验结论：有效规则与非法规则互斥；非法规则留原因跳过，不进替换链路。 */
sealed interface RuleStatus {

    /** 规则可用：正则已通过编译校验。 */
    data class Valid(val rule: ReplaceRule) : RuleStatus

    /**
     * 规则非法：不参与替换。
     *
     * @param rule 原始规则，保留备查，便于上层回写修正
     * @param reason 非法原因（正则编译失败 / 模式空白）；只留结论字符串，不抛异常到内核边界
     */
    data class Invalid(val rule: ReplaceRule, val reason: String) : RuleStatus
}

/** 规则集合分类结论：非空集与空集互斥；空集显式标 EmptyRule，不出空壳有效列表。 */
sealed interface RuleSet {

    /**
     * 非空规则集。
     *
     * @param valid 通过校验、可参与替换的规则
     * @param invalid 校验失败被跳过的规则；逐条留痕供统计
     */
    data class NonEmpty(val valid: List<ReplaceRule>, val invalid: List<RuleStatus.Invalid>) : RuleSet

    /** 输入规则列表为空：没有任何支路可替换，调用方据此走空集口径。 */
    data object EmptyRule : RuleSet
}

/**
 * 替换规则校验器。
 *
 * 为什么校验与替换分开：非法正则若留到替换时才炸，一条坏规则会打断整批文本处理；
 * 先把规则编译成有效 / 非法两份清单，替换期只遍历有效规则，坏规则既不参与命中也不会
 * 让批量流程中断。
 *
 * 不死循环口径：正则只在 [validate] 阶段编译一次，替换期复用；每条规则对当前文本只做
 * 一轮全量替换，不反复替换直到稳定——替换串再命中自身时，多轮回灌会陷入死循环，内核层
 * 不承担收敛责任，需要迭代替换的场景交上层显式驱动。
 */
object ReplaceRules {

    /**
     * 校验单条规则。
     *
     * 模式空白在任何作用域都选不出内容，判 Invalid；正则编译失败（括号不配平、量词
     * 越界等）同判 Invalid，异常类型只留结论不向外抛。
     */
    fun validate(rule: ReplaceRule): RuleStatus {
        if (rule.pattern.isBlank()) {
            return RuleStatus.Invalid(rule, "pattern 空白")
        }
        return try {
            Regex(rule.pattern)
            RuleStatus.Valid(rule)
        } catch (e: RuntimeException) {
            RuleStatus.Invalid(rule, "正则编译失败：${e::class.simpleName}")
        }
    }

    /**
     * 整批规则分类：空列表标 EmptyRule；非空则逐条校验，拆成 valid / invalid 两份。
     *
     * 为什么保留 invalid 清单而不是直接丢弃：统计层要数非法规则条数，装配端要能回写
     * 修正；丢弃后这两类信息都无处可查。
     */
    fun classify(rules: List<ReplaceRule>): RuleSet {
        if (rules.isEmpty()) {
            return RuleSet.EmptyRule
        }
        val valid = mutableListOf<ReplaceRule>()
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
