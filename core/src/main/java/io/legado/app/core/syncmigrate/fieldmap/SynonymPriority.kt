package io.legado.app.core.syncmigrate.fieldmap

/**
 * 同义字段取值优先序：主字段在前、同义词按声明顺序候补，取第一个存在的值（纯 JVM 纯函数）。
 *
 * 为什么空值视同缺席：旧快照里显式存了 null 与「根本没有这个键」在迁移口径下都算缺值，
 * 不能因为键在就阻断后续候补；这样主字段被清空时同义词仍可顶上。
 * 为什么候选来源名随结果回传：映射留痕要能说清「新字段的值取自哪个旧名」，只回值不回源
 * 会让对账时无法回溯。
 */
object SynonymPriority {

    /** 取值命中：来源旧字段名 + 实际取值。 */
    data class Picked(val sourceField: String, val value: Any?)

    /**
     * 按优先序构造候选清单：主字段 [oldField] 居首，同义词依次排在后。
     *
     * @param oldField 主旧字段名。
     * @param synonyms 同义候补清单（声明序即优先序）。
     * @param snapshot 旧快照键值表。
     * @return 候选 (来源字段名, 快照取值) 序列；顺序即优先序。
     */
    fun candidates(
        oldField: String,
        synonyms: List<String>,
        snapshot: Map<String, Any?>,
    ): List<Pair<String, Any?>> {
        val head = listOf(oldField to snapshot[oldField])
        val rest = synonyms.map { it to snapshot[it] }
        return head + rest
    }

    /**
     * 取第一个非 null 候选；全缺席返回 null。
     *
     * @param ordered 按优先序排好的候选清单。
     */
    fun pick(ordered: List<Pair<String, Any?>>): Picked? {
        ordered.firstOrNull { it.second != null }?.let { (name, value) ->
            return Picked(name, value)
        }
        return null
    }
}
