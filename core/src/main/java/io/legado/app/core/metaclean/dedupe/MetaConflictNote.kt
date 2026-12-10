package io.legado.app.core.metaclean.dedupe

import io.legado.app.core.metaclean.field.MetaField

/**
 * 一条冲突记录：字段 key + 去重后的候选值列表（按首次出现顺序）。
 */
data class MetaConflict(
    val key: String,
    val values: List<String>
)

/**
 * 从分组结果中收集冲突：仅保留去重后候选值 >1 的组。
 * 单值组说明各来源一致，不算冲突，不进入报告。
 */
object MetaConflictNote {

    /** 遍历分组；values 用 linkedSetOf 去重并保首现序；size<=1 的组跳过。 */
    fun collect(groups: Map<String, List<MetaField>>): List<MetaConflict> {
        val out = mutableListOf<MetaConflict>()
        for ((key, rows) in groups) {
            val distinct = linkedSetOf<String>()
            rows.forEach { distinct.add(it.rawValue) }
            if (distinct.size > 1) {
                out.add(MetaConflict(key, distinct.toList()))
            }
        }
        return out
    }
}
