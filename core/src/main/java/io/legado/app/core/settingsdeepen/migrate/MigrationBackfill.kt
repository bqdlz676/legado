package io.legado.app.core.settingsdeepen.migrate

import io.legado.app.core.settings.items.model.SettingValue

/**
 * 缺失新键回填：旧快照里有旧键值、新快照缺对应新键时，按旧值补到新键（纯 JVM 纯函数）。
 *
 * 为什么只补「新键缺失」的情形：新键已有值说明当前版本配过，回填不能覆盖用户新配置；
 * 覆盖与否归 [MigrationConflict] 裁决，本件只管缺键补缺，职责单一。
 */
object MigrationBackfill {

    /** 回填留痕：[newKey] 由 [oldKey] 的旧值 [value] 补入。 */
    data class Backfilled(
        val newKey: String,
        val oldKey: String,
        val value: SettingValue,
    )

    /**
     * 回填报告：补入的键值表 + 逐条留痕；不改入参两份快照。
     * @param filled 新键 → 回填值；仅含本次补缺命中的键。
     * @param traces 逐条回填留痕，顺序按映射表声明序。
     */
    data class Report(
        val filled: Map<String, SettingValue>,
        val traces: List<Backfilled>,
    ) {
        /** 回填条数；与 [filled] 键数一致。 */
        fun size(): Int = filled.size
    }

    /**
     * 计算回填结果。
     *
     * @param mapping 旧 → 新映射表。
     * @param oldValues 旧快照键值表；键为旧全限定名。
     * @param newValues 当前新快照键值表；已有的新键不参与补缺。
     */
    fun fill(
        mapping: MigrationMap,
        oldValues: Map<String, SettingValue>,
        newValues: Map<String, SettingValue>,
    ): Report {
        val filled = mutableMapOf<String, SettingValue>()
        val traces = mutableListOf<Backfilled>()

        mapping.entries.forEach { entry ->
            val oldValue = oldValues[entry.oldKey] ?: return@forEach
            // 新键已有值：跳过补缺，留待冲突裁决件判定新旧取舍。
            if (newValues.containsKey(entry.newKey)) return@forEach
            filled[entry.newKey] = oldValue
            traces.add(Backfilled(entry.newKey, entry.oldKey, oldValue))
        }

        return Report(filled = filled.toMap(), traces = traces.toList())
    }
}
