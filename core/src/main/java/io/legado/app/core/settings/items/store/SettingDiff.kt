package io.legado.app.core.settings.items.store

import io.legado.app.core.settings.items.model.SettingValue

/**
 * 两快照差异：新增 / 删除 / 改值三类（纯 JVM，纯函数）。
 *
 * 为什么分三类而不是一串变更串：同步合并、冲突裁决、历史回滚分别只关心其中一类；
 * 归类清楚后，接线层不必再从「全量键值对照」里自己挑新增还是改值。
 */
object SettingDiff {

    /** 一键改值；[oldValue] 在交集内必有值，类型与 [newValue] 一致由快照层保证。 */
    data class ValueChange(
        val key: String,
        val oldValue: SettingValue,
        val newValue: SettingValue,
    )

    /** 差异结果；三类清单各自按键名排序，保证同输入两次输出顺序一致。 */
    data class Diff(
        val added: List<String>,
        val removed: List<String>,
        val changed: List<ValueChange>,
    )

    /**
     * 对照新旧两份快照。
     * @param old 旧快照；为 null 语义上由调用方表达「无历史」，本件不处理 null。
     * @param new 新快照。
     */
    fun between(old: SettingSnapshot, new: SettingSnapshot): Diff {
        val oldKeys = old.keys()
        val newKeys = new.keys()

        val added = (newKeys - oldKeys).sorted()
        val removed = (oldKeys - newKeys).sorted()

        val changed = (oldKeys intersect newKeys)
            .filter { key -> old[key] != new[key] }
            .sorted()
            .map { key ->
                ValueChange(
                    key = key,
                    oldValue = old[key]!!,
                    newValue = new[key]!!,
                )
            }

        return Diff(added = added, removed = removed, changed = changed)
    }
}
