package io.legado.app.core.metaclean.dedupe

import io.legado.app.core.metaclean.field.MetaAliasMap
import io.legado.app.core.metaclean.field.MetaField

/**
 * 字段分组：按 canonical key 把同语义字段归到一组，保留首次出现的插入顺序。
 * 用 LinkedHashMap 保序；分组只做归集，不丢弃任何一行。
 */
object MetaDupGrouper {

    /** 遍历 rows，别名先归一到 canonical key；同组内保持原始先后顺序。 */
    fun group(rows: List<MetaField>): Map<String, List<MetaField>> {
        val out = LinkedHashMap<String, MutableList<MetaField>>()
        for (row in rows) {
            val key = MetaAliasMap.canonical(row.key)
            out.getOrPut(key) { mutableListOf() }.add(row)
        }
        // 返回只读快照，避免调用方改动分组内部列表影响后续统计。
        return out.mapValues { it.value.toList() }
    }
}
