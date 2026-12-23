package io.legado.app.core.i18n.fallback

/**
 * 全缺兜底件：回退链逐级取值落空时，展示键名本身并留痕，保证上层不出现空白态。
 *
 * 为什么独立成件：取值件只给未中结论，「全缺后拿什么上屏」是独立口径；
 * 本件不读资源、不造默认译文、不抛异常。键名为空串时占位 `<missing-key>`，
 * 避免上屏空白；兜底路径与命中路径同带 [ChainTrail.Trail] 留痕。
 */
object MissingKeyFallback {

    /** 出口口径：RESOLVED 命中候选文案；KEY_NAME_FALLBACK 全缺后回显键名。 */
    enum class Outcome { RESOLVED, KEY_NAME_FALLBACK }

    /** 兜底回执：[display] 上屏文案；[outcome] 出口口径；[trail] 链路留痕；[reason] 解释。 */
    data class FallbackOutcome(
        val display: String,
        val outcome: Outcome,
        val trail: ChainTrail.Trail,
        val reason: String,
    )

    /** 空键名占位：全缺且键名本身为空时上屏此占位，禁止空白态。 */
    const val MISSING_KEY_PLACEHOLDER: String = "<missing-key>"

    /**
     * 组合入口：先生成链、逐级取值、展开留痕；命中返回候选文案，未中回显键名（或占位），
     * 两条路径都带回完整留痕，供上层区分「译文命中」与「键名兜底」。
     */
    fun resolve(
        key: String,
        localeTag: String,
        table: Map<String, String>,
        defaultTag: String = LocaleFallbackChain.DEFAULT_FALLBACK_TAG,
    ): FallbackOutcome {
        val chain = LocaleFallbackChain.buildChain(localeTag, defaultTag)
        val result = ChainLookup.lookup(chain, table)
        val trail = ChainTrail.fromLookup(chain, result)

        return when (result) {
            is ChainLookup.LookupResult.Resolved -> FallbackOutcome(
                display = result.hit.value,
                outcome = Outcome.RESOLVED,
                trail = trail,
                reason = "命中候选语言 ${result.hit.matchedTag}（链级 ${result.hit.level}）",
            )
            is ChainLookup.LookupResult.Miss -> FallbackOutcome(
                display = key.ifEmpty { MISSING_KEY_PLACEHOLDER },
                outcome = Outcome.KEY_NAME_FALLBACK,
                trail = trail,
                reason = result.reason,
            )
        }
    }
}
