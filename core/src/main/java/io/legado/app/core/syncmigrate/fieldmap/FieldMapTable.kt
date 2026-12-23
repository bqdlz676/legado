package io.legado.app.core.syncmigrate.fieldmap

/**
 * 旧字段 → 新字段只读索引表（纯 JVM 不可变）。
 *
 * 为什么重复旧主字段构造期拒绝：一个旧主字段只能归属一个新字段；两条映射抢同一旧字段时取值
 * 靠猜，不如建表时暴露清单错误。表内条目顺序保留，回查按声明顺序列出。
 * 未收录字段不在本表判定归属；是否保留由 [FieldMapper] 按「未知字段不丢」口径落地。
 *
 * @param entries 映射条目清单；同一 [FieldMapEntry.oldField] 不得重复。
 */
data class FieldMapTable(val entries: List<FieldMapEntry>) {
    private val byOld: Map<String, FieldMapEntry>

    init {
        val seen = mutableSetOf<String>()
        entries.forEach { entry ->
            require(seen.add(entry.oldField)) { "映射表旧字段重复: ${entry.oldField}" }
        }
        byOld = entries.associate { it.oldField to it }
    }

    /** 旧主字段查条目；未收录返回 null，不抛异常、不捏造字段名。 */
    fun entryOf(oldField: String): FieldMapEntry? = byOld[oldField]

    /** 旧主字段查新字段；未收录返回 null。 */
    fun newFieldOf(oldField: String): String? = byOld[oldField]?.newField

    /** 表内条目数量。 */
    fun size(): Int = entries.size

    companion object {
        /** 空映射表：无可迁字段；未知字段全部原样保留。 */
        val Empty: FieldMapTable = FieldMapTable(emptyList())
    }
}
