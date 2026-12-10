package io.legado.app.core.a2.lang2

/** 匹配层级：EXACT 规范化全等；PRIMARY 主语言相同；DEFAULT 回落默认；FALLBACK 无任何可选。 */
enum class MatchTier { EXACT, PRIMARY, DEFAULT, FALLBACK }

/** 匹配回执：chosen 仅 FALLBACK 时为 null。 */
data class MatchResult(val chosen: LangTag?, val tier: MatchTier)

/**
 * 语言匹配降级器：精确 → 主语言 → 默认 → 兜底。
 *
 * 为什么逐级降级而不是只认精确：用户系统标签常带区域或脚本差异（zh-Hans-CN 与 zh-CN），
 * 精确比对会把同语言误判为不可用；主语言层兜底后，无可用项再退默认，全程不静默编造选择。
 */
object Matcher {

    /**
     * 在 available 中为 user 选标签；user 为 null（解析失败）时直接走默认/兜底。
     * default 为空且无可用项时标 FALLBACK，chosen 为 null。
     */
    fun match(user: LangTag?, available: List<LangTag>, default: LangTag?): MatchResult {
        if (user != null) {
            available.firstOrNull { it.normalized == user.normalized }?.let {
                return MatchResult(it, MatchTier.EXACT)
            }
            available.firstOrNull { it.primary == user.primary }?.let {
                return MatchResult(it, MatchTier.PRIMARY)
            }
        }
        if (default != null) return MatchResult(default, MatchTier.DEFAULT)
        return MatchResult(null, MatchTier.FALLBACK)
    }
}
