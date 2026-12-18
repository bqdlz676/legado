package io.legado.app.core.theme.v3

/**
 * 主题别名映射（淘宝 `alicart_theme_alias_list.json` / QQ `theme_mapping.json` 语义，A 级）。
 *
 * 〔口径〕别名只改映射：[aliasToKey] 把别名页 key 映射到规范页 key；未命中、空表、
 * null 入参一律原样回落 pageKey——映射函数本身不拆页 key、不改页 key 结构、不生成新 key。
 * 映射表目标为空白串时回落原 key，防止脏映射把页面 key 打成空串。
 */
class ThemeAliasMap(mappings: Map<String, String>?) {

    private val aliases: Map<String, String> = mappings.orEmpty()
        .mapNotNull { (alias, target) ->
            if (alias.isBlank() || target.isBlank()) null else alias.trim() to target.trim()
        }
        .toMap()

    /** 别名 → 规范页 key；null/空白/未命中返回原入参（null 回 ""）。 */
    fun aliasToKey(pageKey: String?): String {
        val key = pageKey ?: return ""
        if (key.isBlank()) return key
        return aliases[key] ?: key
    }

    /** 表内有效别名数量（诊断用）。 */
    fun size(): Int = aliases.size
}
