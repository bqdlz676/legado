package io.legado.app.core.a2.lang2

/**
 * 语言层画像快照：解析次数、invalid/fallback 计数、主语言分布。
 *
 * 分布按主语言聚合：区域与脚本差异不计入分布噪声，上层据此看覆盖了哪些语种。
 */
data class LangStats(
    val parsed: Long,
    val invalid: Long,
    val fallback: Long,
    val distribution: Map<String, Long>,
) {

    companion object {
        /** 空基线：三项计数与分布归零。 */
        val Empty: LangStats = LangStats(0, 0, 0, emptyMap())
    }

    /** 覆盖的不同主语言数；空分布为 0。 */
    val distinctLanguages: Int get() = distribution.size

    /** 非法解析占比：分母为解析总次数，为 0 不除零。 */
    val invalidRatio: Double
        get() = if (parsed == 0L) 0.0 else invalid.toDouble() / parsed
}

/** 累计解析与匹配事件，收口为只读快照。 */
class LangProfiler {

    private var parsed = 0L
    private var invalid = 0L
    private var fallback = 0L
    private val distribution = LinkedHashMap<String, Long>()

    /** 记一次解析结果；合法标签并入分布，非法计入 invalid。 */
    fun recordParse(result: TagResult) {
        parsed++
        if (result.status == TagStatus.INVALID) {
            invalid++
        } else {
            val primary = result.tag!!.primary
            distribution[primary] = (distribution[primary] ?: 0L) + 1L
        }
    }

    /** 记一次匹配结果；FALLBACK 计入 fallback。 */
    fun recordMatch(result: MatchResult) {
        if (result.tier == MatchTier.FALLBACK) fallback++
    }

    fun snapshot(): LangStats = LangStats(parsed, invalid, fallback, distribution.toMap())
}
