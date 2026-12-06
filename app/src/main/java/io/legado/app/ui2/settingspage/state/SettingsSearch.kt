package io.legado.app.ui2.settingspage.state

/**
 * 设置条目检索：标题与副标题都参与匹配，大小写不敏感。
 *
 * 边界：
 *  - 关键词为空（含纯空白）返回空表，不退回全量条目；
 *  - 命中结果按分组平铺顺序输出，不保留分组层级；
 *  - 匹配为子串包含，不去重、不改写原文。
 */
fun search(groups: List<SettingGroup>, kw: String): List<SettingItem> {
    val query = kw.trim()
    if (query.isEmpty()) return emptyList()
    return groups.flatMap { it.items }.filter { item ->
        item.title.contains(query, ignoreCase = true) ||
            item.subtitle.contains(query, ignoreCase = true)
    }
}
