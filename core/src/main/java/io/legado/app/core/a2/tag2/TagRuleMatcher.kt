package io.legado.app.core.a2.tag2

/** 标签匹配支路：包含 / 前缀 / 正则式字符串。 */
enum class TagMatchMode {

    /** 包含支路：pattern 作为子串出现即命中。 */
    CONTAINS,

    /** 前缀支路：文本以 pattern 开头即命中。 */
    PREFIX,

    /** 正则支路：pattern 编译为表达式后按包含匹配；坏表达式跳过不打断批量。 */
    REGEX,
}

/**
 * 标签匹配域三态判定。
 *
 * 为什么独立成 sealed：每次匹配都要区分「正常命中」「多规则命中后按优先级取舍」「非法输入
 * 兜底」，上层按分支处理；封成 sealed 后穷举编译期可查。
 */
sealed interface Tag2Verdict {

    /** 规则有效且命中（或无命中但规则集合法）。 */
    object Assumed : Tag2Verdict

    /** 多条规则同时命中，已走确定性取舍支路。 */
    object Clamped : Tag2Verdict

    /** 规则集为空、文本空白或正则全部非法，结果兜底不可信。 */
    object Invalid : Tag2Verdict
}

/**
 * 一条标签策略。
 *
 * @param id 策略标识；同优先级并列时按它做字典序破平
 * @param tag 命中后挂到条目上的标签
 * @param mode 匹配支路
 * @param pattern 模式串；正则支路为表达式，其余为字面量
 * @param priority 优先级数值，越大越优先
 */
data class TagPolicy(
    val id: String,
    val tag: String,
    val mode: TagMatchMode,
    val pattern: String,
    val priority: Int,
)

/**
 * 单条匹配结论。
 *
 * @param matched 是否有策略命中
 * @param policyId 胜出策略标识；未命中为空串
 * @param tag 胜出标签；未命中为空串
 * @param score 匹配得分（优先级折算 + 支路加成）
 * @param verdict 三态判定
 */
data class TagMatch(
    val matched: Boolean,
    val policyId: String,
    val tag: String,
    val score: Double,
    val verdict: Tag2Verdict,
)

/**
 * 标签规则匹配器：遍历策略支路命中，多命中交 [PriorityArbiter] 确定性取舍。
 *
 * 为什么正则编译失败只跳过该条：坏表达式不应打断整批匹配；跳过留痕后由统计层数非法
 * 规则条数，匹配期不抛异常穿出内核边界。
 */
object TagRuleMatcher {

    /** 前缀支路命中加成。 */
    private const val PREFIX_BONUS = 0.05

    /** 正则支路命中加成。 */
    private const val REGEX_BONUS = 0.10

    /**
     * 对 [text] 跑 [policies] 策略集。
     */
    fun match(policies: List<TagPolicy>, text: String): TagMatch {
        if (policies.isEmpty() || text.isBlank()) {
            return TagMatch(matched = false, policyId = "", tag = "", score = 0.0, verdict = Tag2Verdict.Invalid)
        }

        val hits = mutableListOf<TagPolicy>()
        var sawInvalidRegex = false

        for (policy in policies) {
            if (policy.id.isBlank() || policy.pattern.isBlank()) {
                continue
            }
            when (policy.mode) {
                TagMatchMode.CONTAINS -> {
                    if (policy.pattern in text) hits += policy
                }
                TagMatchMode.PREFIX -> {
                    if (text.startsWith(policy.pattern)) hits += policy
                }
                TagMatchMode.REGEX -> {
                    val compiled = runCatching { Regex(policy.pattern) }
                    if (compiled.isFailure) {
                        sawInvalidRegex = true
                        continue
                    }
                    if (compiled.getOrThrow().containsMatchIn(text)) {
                        hits += policy
                    }
                }
            }
        }

        if (hits.isEmpty()) {
            val verdict = if (sawInvalidRegex) Tag2Verdict.Invalid else Tag2Verdict.Assumed
            return TagMatch(matched = false, policyId = "", tag = "", score = 0.0, verdict = verdict)
        }

        val winner = PriorityArbiter.choose(hits)
        val score = winner.priority / 100.0 + modeBonus(winner.mode)
        val verdict = if (hits.size > 1) Tag2Verdict.Clamped else Tag2Verdict.Assumed
        return TagMatch(
            matched = true,
            policyId = winner.id,
            tag = winner.tag,
            score = score,
            verdict = verdict,
        )
    }

    /** 支路加成：包含无加成，前缀与正则按识别成本给小幅系数。 */
    private fun modeBonus(mode: TagMatchMode): Double = when (mode) {
        TagMatchMode.CONTAINS -> 0.0
        TagMatchMode.PREFIX -> PREFIX_BONUS
        TagMatchMode.REGEX -> REGEX_BONUS
    }
}
