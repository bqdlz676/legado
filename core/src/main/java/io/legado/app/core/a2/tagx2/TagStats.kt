package io.legado.app.core.a2.tagx2

/**
 * 标签匹配只读统计快照：匹配结束后任何操作都不改这份数值。
 *
 * @param ruleCount 通过校验、可参与匹配的有效规则数
 * @param regexHits 正则支路累计命中条数（多标签命中时逐条计入）
 * @param containsHits 包含支路累计命中条数
 * @param prefixHits 前缀支路累计命中条数
 * @param multiCount 输出 Multi（两条及以上标签命中）的查询条数
 * @param noHitCount 输出 NoHit 的查询条数
 * @param invalidCount 校验失败被跳过的规则条数
 */
data class TagStats(
    val ruleCount: Int,
    val regexHits: Int,
    val containsHits: Int,
    val prefixHits: Int,
    val multiCount: Int,
    val noHitCount: Int,
    val invalidCount: Int,
) {

    companion object {

        /** 空规则集归零快照：所有计数为 0。
         *  为什么显式造一份：空集口径唯一，上层展示统计不必再判空。 */
        val Empty: TagStats = TagStats(
            ruleCount = 0,
            regexHits = 0,
            containsHits = 0,
            prefixHits = 0,
            multiCount = 0,
            noHitCount = 0,
            invalidCount = 0,
        )

        /** 由累加器装快照；计数全为整数累加，无除零口径需要兜底。 */
        fun snapshot(
            ruleCount: Int,
            regexHits: Int,
            containsHits: Int,
            prefixHits: Int,
            multiCount: Int,
            noHitCount: Int,
            invalidCount: Int,
        ): TagStats = TagStats(
            ruleCount = ruleCount,
            regexHits = regexHits,
            containsHits = containsHits,
            prefixHits = prefixHits,
            multiCount = multiCount,
            noHitCount = noHitCount,
            invalidCount = invalidCount,
        )
    }
}

/**
 * 匹配期统计累加器：只增不改，与只读快照分开。
 *
 * 为什么支路命中数与结论条数分开记：支路数回答「哪条规则族在召回」，结论数回答
 * 「查询被打成几标签」；混在一个计数里既看不出支路强弱，也核对不出 multi 与 noHit
 * 是否覆盖了全部查询。
 */
class TagStatsRecorder {

    private var rules = 0
    private var invalid = 0
    private var regexHits = 0
    private var containsHits = 0
    private var prefixHits = 0
    private var multi = 0
    private var noHit = 0

    /** 记一批规则的校验结果：有效规则数与非法规则数分别入账。 */
    fun addRules(validCount: Int, invalidCount: Int) {
        rules += validCount
        invalid += invalidCount
    }

    /** 记一条匹配结论；命中支路逐条累计，NoHit 单独计数。 */
    fun addOutcome(outcome: MatchOutcome) {
        when (outcome) {
            is MatchOutcome.Multi -> {
                multi += 1
                countHits(outcome.hits)
            }
            is MatchOutcome.Single -> countHits(listOf(outcome.hit))
            MatchOutcome.NoHit -> noHit += 1
        }
    }

    private fun countHits(hits: List<TagHit>) {
        for (hit in hits) {
            when (hit.type) {
                RuleType.REGEX -> regexHits += 1
                RuleType.CONTAINS -> containsHits += 1
                RuleType.PREFIX -> prefixHits += 1
            }
        }
    }

    /** 复制当前计数为只读快照。 */
    fun snapshot(): TagStats = TagStats.snapshot(
        ruleCount = rules,
        regexHits = regexHits,
        containsHits = containsHits,
        prefixHits = prefixHits,
        multiCount = multi,
        noHitCount = noHit,
        invalidCount = invalid,
    )
}
