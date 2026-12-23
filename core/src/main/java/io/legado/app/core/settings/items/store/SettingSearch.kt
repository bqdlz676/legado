package io.legado.app.core.settings.items.store

/**
 * 设置项检索：按键名与分组中文模糊匹配，返回高亮区间（纯 JVM，纯函数）。
 *
 * 与上层 `SettingsSearchIndex` 的分工：后者做标题 / 别名 / 说明多档打分排序；本件只服务
 * items 层的轻量检索，命中域为键名、分组、中文标题三域，子串即命中。空关键词按规格返空表，
 * 不做全量兜底（全量展示由界面层直接遍历分组完成）。查询一律字面 `indexOf`，不编译正则。
 */
object SettingSearch {

    /** 命中域；序数即优先级（小者靠前）。 */
    enum class MatchField { NAME, GROUP, LABEL }

    /** 高亮区间：半开区间 [start, endExclusive)，下标基于归一后用于比较的文本。 */
    data class HighlightSpan(val start: Int, val endExclusive: Int)

    /** 一条可检索项声明。 */
    data class SearchEntry(
        /** 全限定名 `group.name`。 */
        val keyPath: String,
        /** 键名（第一命中域）。 */
        val name: String,
        /** 分组名（第二命中域，可为中文）。 */
        val group: String,
        /** 中文标题 / 说明（第三命中域）。 */
        val label: String,
    )

    /** 单条命中；[spans] 为命中域上的高亮区间。 */
    data class SearchHit(
        val entry: SearchEntry,
        val field: MatchField,
        val spans: List<HighlightSpan>,
    )

    /**
     * 执行一次检索。
     * @param entries 项清单；顺序即结果顺序，并列时稳定兜底。
     * @param query 查询串；null、空串或纯空白归一后为空，直接返空表。
     */
    fun search(entries: List<SearchEntry>, query: String?): List<SearchHit> {
        val normalized = normalize(query)
        if (normalized.isEmpty()) return emptyList()

        return entries.mapNotNull { entry -> evaluate(entry, normalized) }
    }

    /** 单项最佳命中：按 name → group → label 优先级取最先命中的域。 */
    private fun evaluate(entry: SearchEntry, query: String): SearchHit? {
        return matchField(entry, entry.name, MatchField.NAME, query)
            ?: matchField(entry, entry.group, MatchField.GROUP, query)
            ?: matchField(entry, entry.label, MatchField.LABEL, query)
    }

    /** 单域子串命中；未命中返回 null。纯 `indexOf`，不编译正则。 */
    private fun matchField(
        entry: SearchEntry,
        text: String,
        field: MatchField,
        query: String,
    ): SearchHit? {
        val norm = normalize(text)
        if (norm.isEmpty()) return null
        val start = norm.indexOf(query)
        if (start < 0) return null
        return SearchHit(
            entry = entry,
            field = field,
            spans = listOf(HighlightSpan(start, start + query.length)),
        )
    }

    /** 文本归一：小写 → 去首尾空白 → 剔除内部空白；空白按字符逐条过滤，不用正则。 */
    private fun normalize(raw: String?): String {
        if (raw == null) return ""
        return raw.lowercase().trim().filterNot { it.isWhitespace() }
    }
}
