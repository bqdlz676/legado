package io.legado.app.core.a2.tagx2

/**
 * 待匹配书目查询：书名与作者分开留痕，匹配文本在拼接处归一，避免上层自行拼接
 * 时漏掉分隔符导致前缀 / 包含判断串位。
 *
 * @param title 书名；空白段不伪造标题，原样保留由匹配支路判空
 * @param author 作者；与书名以单个空白拼接为待匹配文本
 */
data class MatchQuery(
    val title: String,
    val author: String,
) {

    /** 待匹配文本：书名与作者以空白分隔；两段都空白时返回空串，匹配支路自然 NoHit。 */
    fun text(): String = listOf(title.trim(), author.trim())
        .filter { it.isNotEmpty() }
        .joinToString(" ")
}

/**
 * 单条命中结果。
 *
 * @param tag 命中标签
 * @param weight 命中规则权重，用于多标签排序
 * @param type 命中支路，便于统计各类命中次数
 * @param ruleId 命中规则标识，回源对账用
 */
data class TagHit(
    val tag: String,
    val weight: Double,
    val type: RuleType,
    val ruleId: String,
)

/** 批量匹配结论：多标签、单标签、无命中三态互斥；无命中显式标 NoHit，不出空壳列表。 */
sealed interface MatchOutcome {

    /** 两条及以上不同标签命中；hits 已按权重降序、标签升序排好。 */
    data class Multi(val hits: List<TagHit>) : MatchOutcome

    /** 恰好一条标签命中。 */
    data class Single(val hit: TagHit) : MatchOutcome

    /** 全部有效规则均未命中（含规则集为空的情形）。 */
    data object NoHit : MatchOutcome
}

/**
 * 书名作者批量标签匹配器。
 *
 * 同标签多条规则命中时只留权重最高的一条：同一标签挂两次没有信息增量，反而会让
 * 多标签排序把一个标签重复计数；权重打平保留首现规则，保证结果可复现。
 */
object TagMatcher {

    /**
     * 单条查询匹配。规则先经 [TagRules.classify] 过滤，非法规则不参与命中也不打断流程。
     */
    fun match(query: MatchQuery, rules: List<TagRule>): MatchOutcome {
        val valid = validRules(rules) ?: return MatchOutcome.NoHit
        return resolve(valid, query.text())
    }

    /**
     * 批量匹配：规则集只校验一次，复用给每条查询；避免每条查询重复编译正则。
     */
    fun matchAll(queries: List<MatchQuery>, rules: List<TagRule>): List<MatchOutcome> {
        val valid = validRules(rules) ?: return queries.map { MatchOutcome.NoHit }
        return queries.map { resolve(valid, it.text()) }
    }

    /** 分类规则集；空集返回 null，调用方统一走 NoHit 口径。 */
    private fun validRules(rules: List<TagRule>): List<TagRule>? {
        val ruleSet = TagRules.classify(rules)
        return (ruleSet as? RuleSet.NonEmpty)?.valid
    }

    /**
     * 有效规则对单段文本的命中归并：同标签留最高权重，再按权重降序、标签升序排好。
     * 单条与批量两条入口共用本函数，避免去重排序口径在两处漂移。
     */
    private fun resolve(valid: List<TagRule>, text: String): MatchOutcome {
        val byTag: MutableMap<String, TagHit> = linkedMapOf()
        for (rule in valid) {
            if (!TagRules.match(rule, text)) continue
            val hit = TagHit(rule.tag, rule.weight, rule.type, rule.id)
            val previous = byTag[rule.tag]
            if (previous == null || hit.weight > previous.weight) {
                byTag[rule.tag] = hit
            }
        }
        val hits = byTag.values.sortedWith(
            compareByDescending<TagHit> { it.weight }.thenBy { it.tag },
        )
        return when (hits.size) {
            0 -> MatchOutcome.NoHit
            1 -> MatchOutcome.Single(hits.first())
            else -> MatchOutcome.Multi(hits)
        }
    }
}
