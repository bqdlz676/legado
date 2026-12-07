package io.legado.app.core.syncmigrate.fieldmap

/**
 * 旧快照 → 新快照映射编排：按表迁字段、按优先序取值、未收录字段原样保留不丢（纯 JVM 纯函数）。
 *
 * 为什么未知字段进保留表而不是丢弃：旧版本可能带新版本不认识的扩展字段，迁移阶段先保全
 * 原始值，等上层识别后再处置；直接丢字段是不可逆损失，本件不做删除决定。
 * 为什么映射命中与未知保留分两张表：命中项已改名为新字段，保留项仍是旧名；混在一张表里
 * 会让「新快照已有键」与「待识别旧键」对账时分不清。
 */
object FieldMapper {

    /** 映射留痕：新字段值取自来源旧字段；[viaSynonym] 标记是否走了同义词候补。 */
    data class MapTrace(
        val newField: String,
        val sourceField: String,
        val value: Any?,
        val viaSynonym: Boolean,
    )

    /**
     * 映射回执：迁好的新字段表 + 原样保留的未知字段表 + 逐条留痕；不改入参快照。
     *
     * @param mapped 新字段 → 取值；仅含本次映射命中的字段。
     * @param retainedUnknown 未收录旧字段 → 原值；键仍为旧名，等待上层识别。
     * @param traces 逐条映射留痕，顺序按映射表声明序。
     */
    data class MappedReport(
        val mapped: Map<String, Any?>,
        val retainedUnknown: Map<String, Any?>,
        val traces: List<MapTrace>,
    ) {
        /** 映射命中条数；与 [mapped] 键数一致。 */
        fun mappedSize(): Int = mapped.size

        /** 原样保留的未知字段条数。 */
        fun retainedSize(): Int = retainedUnknown.size
    }

    /**
     * 执行一次字段映射。
     *
     * @param table 旧 → 新映射表。
     * @param oldValues 旧快照键值表；键为旧全限定名。
     */
    fun map(table: FieldMapTable, oldValues: Map<String, Any?>): MappedReport {
        val mapped = mutableMapOf<String, Any?>()
        val traces = mutableListOf<MapTrace>()
        val consumed = mutableSetOf<String>()

        table.entries.forEach { entry ->
            val ordered = SynonymPriority.candidates(entry.oldField, entry.synonyms, oldValues)
            val picked = SynonymPriority.pick(ordered) ?: return@forEach
            mapped[entry.newField] = picked.value
            consumed.add(entry.oldField)
            consumed.addAll(entry.synonyms)
            traces.add(
                MapTrace(
                    newField = entry.newField,
                    sourceField = picked.sourceField,
                    value = picked.value,
                    viaSynonym = picked.sourceField != entry.oldField,
                ),
            )
        }

        // 未被任何映射条目（主字段或同义词）覆盖的旧键，原样保留，不丢。
        val retained = oldValues.filterKeys { it !in consumed }
        return MappedReport(
            mapped = mapped.toMap(),
            retainedUnknown = retained.toMap(),
            traces = traces.toList(),
        )
    }
}
