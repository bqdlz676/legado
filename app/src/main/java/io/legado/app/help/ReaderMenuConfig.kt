package io.legado.app.help

import com.google.gson.Gson

/**
 * The user-facing partition and order of the reader overflow actions.
 *
 * Actions that are unavailable for the current book are simply omitted when
 * the menu is rendered; they remain in this config so a later book can use the
 * same preference without migration.
 */
data class ReaderMenuConfig(
    val primary: List<String> = emptyList(),
    val more: List<String> = emptyList()
) {

    /** 序列化为 JSON 落盘；菜单分区与顺序跨会话保留，不必每次重排。 */
    fun toJson(): String = gson.toJson(this)

    /**
     * 归一配置：剔除未知与重复项并保序；新动作默认进一级菜单。
     * 为什么新动作进 primary：对齐初始全选口径；显式收进 more 的条目保留隐藏位置，不被新动作顶回一级。
     */
    fun normalized(knownKeys: List<String> = ALL_KEYS): ReaderMenuConfig {
        val known = knownKeys.toHashSet()
        val seen = LinkedHashSet<String>()
        val normalizedPrimary = primary.filterTo(ArrayList()) {
            it in known && seen.add(it)
        }
        val normalizedMore = more.filterTo(ArrayList()) {
            it in known && seen.add(it)
        }
        // New actions default to the first-level menu, matching the initial
        // configuration where every supported action is selected.
        knownKeys.filterTo(normalizedPrimary) { seen.add(it) }
        return ReaderMenuConfig(normalizedPrimary, normalizedMore)
    }

    companion object {
        private val gson = Gson()

        val ALL_KEYS = listOf(
            "bookmark",
            "highlightRule",
            "editContent",
            "pageAnim",
            "getProgress",
            "coverProgress",
            "reverseContent",
            "simulatedReading",
            "replace",
            "sameTitleRemoved",
            "reSegment",
            "delRubyTag",
            "delHTag",
            "imageStyle",
            "reimportSource",
            "updateToc",
            "effectiveReplaces",
            "log",
            "help"
        )

        /** 初始配置：全部动作进一级菜单，对齐首次使用时的菜单排布。 */
        fun default(): ReaderMenuConfig = ReaderMenuConfig(primary = ALL_KEYS)

        /**
         * 从 JSON 还原；空串/坏 JSON 回退默认。
         * 为什么回退默认：偏好解析失败不能让菜单空白，缺省全选比空菜单更可用。
         */
        fun fromJson(json: String?): ReaderMenuConfig {
            if (json.isNullOrBlank()) return default()
            val parsed = runCatching {
                gson.fromJson(json, ReaderMenuConfig::class.java)
            }.getOrNull() ?: return default()
            @Suppress("USELESS_ELVIS")
            return ReaderMenuConfig(
                primary = parsed.primary ?: emptyList(),
                more = parsed.more ?: emptyList()
            )
        }
    }
}
