package io.legado.app.core.glossary.term

/**
 * 词条内存表：同 id 覆盖并保留原位；归一化词重复但 id 不同视为新词条追加。
 * 适用条件：纯函数式更新，返回新列表、不改入参；不做跨 id 同义词合并。
 */
object TermStore {

    fun upsert(items: List<TermEntry>, entry: TermEntry): List<TermEntry> {
        val index = items.indexOfFirst { it.id == entry.id }
        return if (index >= 0) {
            // 覆盖保位：只替换对应位置的内容，前后词条顺序不动。
            items.mapIndexed { i, item -> if (i == index) entry else item }
        } else {
            // 新 id 直接追加；即便词面与既有词条相同也不合并、不抛异常。
            items + entry
        }
    }
}
