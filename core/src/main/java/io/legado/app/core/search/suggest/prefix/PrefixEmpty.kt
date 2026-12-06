package io.legado.app.core.search.suggest.prefix

/**
 * 无命中兜底：给最近热词两条而非空表。
 *
 * 为什么固定两条：前缀零命中时下拉不能留白（规格要求不空表）；两条热词既占住界面又不喧宾夺主，
 * 给用户回点热门入口。热词按上游传入顺序视为「最近」，本件只做去空白 / 去重 / 取前两条，
 * 不重排热度、不读时钟。
 */
object PrefixEmpty {

    /** 兜底固定条数；规格钉死两条。 */
    const val FALLBACK_COUNT: Int = 2

    /**
     * 取兜底热词：逐条去首尾空白、去重、保原顺序，取前两条；不足两条时给出现有非空项；
     * 全部空白才返回空表（由调用方另走上层兜底）。
     */
    fun fallback(hotWords: List<String>): List<String> {
        val seen = LinkedHashSet<String>()
        for (raw in hotWords) {
            val word = raw.trim()
            if (word.isNotEmpty()) {
                seen.add(word)
                if (seen.size == FALLBACK_COUNT) break
            }
        }
        return seen.toList()
    }
}
