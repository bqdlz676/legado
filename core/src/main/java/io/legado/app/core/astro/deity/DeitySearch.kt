package io.legado.app.core.astro.deity

/**
 * 神祇检索：在条目表上按正名 / 别名 / 司职三字段做子串匹配，纯函数、不补全、不联想。
 *
 * 命中口径：任一字段包含关键词即命中；关键词去首尾空白，空词返空表。结果按条目首现序，
 * 截到 [limit] 条；limit 非正时返空表。不做拼音 / 繁简转换，转换归归一化层职责。
 */
class DeitySearch(deities: List<Deity>) {
    private val entries: List<Deity> = deities

    /**
     * 检索神祇。
     * @param kw 关键词；只在 name / alias / domain（司职）三字段内匹配。
     * @param limit 回条上限。
     */
    fun search(kw: String, limit: Int = DEFAULT_LIMIT): List<Deity> {
        val token = kw.trim()
        if (token.isEmpty() || limit <= 0) return emptyList()
        return entries.filter { matches(it, token) }.take(limit)
    }

    private fun matches(deity: Deity, token: String): Boolean =
        deity.name.contains(token) ||
            deity.aliasList().any { it.contains(token) } ||
            deity.domain?.contains(token) == true

    companion object {
        /** 默认回条上限：一屏候选余量，防长表一次性铺开。 */
        const val DEFAULT_LIMIT: Int = 20
    }
}
