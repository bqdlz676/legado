package io.legado.app.core.astro.deity

/**
 * 神祇条目域模型：只承载可回源字段，纯 JVM 纯数据，不渲染、不算星历、不联网、不取时钟。
 *
 * 字段口径（对齐本包检索契约）：
 *  - [id] 稳定条目键，与关系表端点同值；
 *  - [name] 正名；
 *  - [alias] 原始别名串，多个别名以 `|` 分隔（源表实测写法，如「余庆|余天君」），保留原串不拆丢；
 *  - [rank] 位阶：封神部别 / 五岳之首等明确位阶，无位阶留空，不据职司猜位阶；
 *  - [domain] 司职句：源表 `office` 列（如「其神句芒」「雷部二十四位天君正神」）；
 *  - [asterismId] 星官对应键：源表现未出此列，一律留空；将来补列后回填，无对应绝不据名猜配；
 *  - [source] 回源锚点「书名:行号」，行号缺失则只留书名，不补行号。
 */
data class Deity(
    val id: String,
    val name: String,
    val alias: String? = null,
    val rank: String? = null,
    val domain: String? = null,
    val asterismId: String? = null,
    val source: String? = null,
) {
    /** 别名拆分：`|` 分隔，去空白去空项；无别名返空表。供检索与消歧逐字比对用。 */
    fun aliasList(): List<String> {
        val raw = alias ?: return emptyList()
        return raw.split(ALIAS_SEPARATOR)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
    }

    companion object {
        /** 别名分隔符：源表实测以竖线连写，不另造逗号 / 顿号混排口径。 */
        private const val ALIAS_SEPARATOR = "|"
    }
}
