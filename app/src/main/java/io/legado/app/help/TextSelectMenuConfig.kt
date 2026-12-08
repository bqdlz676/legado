package io.legado.app.help

import com.google.gson.Gson

data class TextSelectMenuConfig(
    val bar: List<String> = emptyList(),
    val more: List<String> = emptyList()
) {

    /** 序列化为 JSON 落盘；选区菜单的分区与顺序跨会话保留，不必每次重排。 */
    fun toJson(): String = gson.toJson(this)

    /**
     * 归一配置：剔除未知与重复项并保序；新动作进 more，已存 bar 条目不被挪动。
     * 为什么新动作进 more：对齐旧偏好口径，避免版本升级把用户收起的菜单项顶回主栏。
     */
    fun normalized(knownKeys: List<String> = ALL_KEYS): TextSelectMenuConfig {
        val known = knownKeys.toHashSet()
        val seen = LinkedHashSet<String>()
        val normalizedBar = bar.filterTo(ArrayList()) { it in known && seen.add(it) }
        val normalizedMore = more.filterTo(ArrayList()) { it in known && seen.add(it) }
        knownKeys.filterTo(normalizedMore) { seen.add(it) }
        return TextSelectMenuConfig(normalizedBar, normalizedMore)
    }

    /**
     * 按配置把内置项与整组「处理文本」应用分到 bar/more；未配置的未来项落 more。
     * 为什么处理文本整组移动：外部应用是一组条目，要么随主栏要么随更多栏，不能拆散。
     */
    fun <T> partitionItems(
        builtInItems: Map<String, T>,
        processTextItems: List<T>,
        allItems: List<T>
    ): TextSelectMenuPartition<T> {
        val normalized = normalized()
        val placed = LinkedHashSet<T>()
        val barItems = ArrayList<T>()
        val moreItems = ArrayList<T>()

        fun addItems(key: String, target: MutableList<T>) {
            val items = if (key == KEY_PROCESS_TEXT) {
                processTextItems
            } else {
                listOfNotNull(builtInItems[key])
            }
            items.filterTo(target) { placed.add(it) }
        }

        normalized.bar.forEach { addItems(it, barItems) }
        normalized.more.forEach { addItems(it, moreItems) }
        allItems.filterTo(moreItems) { placed.add(it) }
        return TextSelectMenuPartition(barItems, moreItems)
    }

    companion object {
        const val KEY_REPLACE = "replace"
        const val KEY_COPY = "copy"
        const val KEY_BOOKMARK = "bookmark"
        const val KEY_HIGHLIGHT = "highlight"
        const val KEY_ALOUD = "aloud"
        const val KEY_ALOUD_FROM_HERE = "aloudFromHere"
        const val KEY_DICT = "dict"
        const val KEY_SEARCH = "search"
        const val KEY_BROWSER = "browser"
        const val KEY_SHARE = "share"
        const val KEY_PROCESS_TEXT = "processText"

        val ALL_KEYS = listOf(
            KEY_REPLACE,
            KEY_COPY,
            KEY_BOOKMARK,
            KEY_HIGHLIGHT,
            KEY_ALOUD,
            KEY_ALOUD_FROM_HERE,
            KEY_DICT,
            KEY_SEARCH,
            KEY_BROWSER,
            KEY_SHARE,
            KEY_PROCESS_TEXT
        )

        val DEFAULT_BAR = listOf(KEY_REPLACE, KEY_COPY, KEY_BOOKMARK, KEY_HIGHLIGHT, KEY_ALOUD, KEY_ALOUD_FROM_HERE)
        val DEFAULT_MORE = listOf(KEY_DICT, KEY_SEARCH, KEY_BROWSER, KEY_SHARE, KEY_PROCESS_TEXT)

        private val gson = Gson()

        /** 初始默认：主栏与更多栏按出厂排布，对齐首次长按选中时的菜单。 */
        fun default() = TextSelectMenuConfig(DEFAULT_BAR, DEFAULT_MORE)

        /**
         * 从 JSON 还原；空串/坏 JSON 回退默认。
         * 为什么回退默认：偏好解析失败不能让选区菜单空白，缺省排布比空菜单更可用。
         */
        fun fromJson(json: String?): TextSelectMenuConfig {
            if (json.isNullOrBlank()) return default()
            val parsed = runCatching {
                gson.fromJson(json, TextSelectMenuConfig::class.java)
            }.getOrNull() ?: return default()
            @Suppress("USELESS_ELVIS")
            return TextSelectMenuConfig(parsed.bar ?: emptyList(), parsed.more ?: emptyList())
        }

        /**
         * 旧「展开文本菜单」开关迁移：开启则全部动作进主栏，否则回默认排布。
         * 为什么保留旧开关口径：老版本开启过展开菜单的用户，升级后不应被收回到更多栏。
         */
        fun migrateFrom(expandTextMenu: Boolean): TextSelectMenuConfig {
            return if (expandTextMenu) {
                TextSelectMenuConfig(ALL_KEYS, emptyList())
            } else {
                default()
            }
        }
    }
}

/** 分区结果：主栏与更多栏条目并列；泛型保留内置项与外部应用项的实际类型。 */
data class TextSelectMenuPartition<T>(
    val bar: List<T>,
    val more: List<T>
)
