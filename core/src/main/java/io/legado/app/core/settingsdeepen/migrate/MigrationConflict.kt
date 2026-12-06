package io.legado.app.core.settingsdeepen.migrate

import io.legado.app.core.settings.items.model.SettingValue

/**
 * 新旧值冲突裁决：同一新键既有旧快照迁来的旧值、又有当前新快照的新值时，新键优先。
 *
 * 为什么新值优先而不是保留旧值：迁移发生在版本升级之后，新快照里的值是用户在当前版本
 * 下的选择，旧值只是历史遗留；覆盖新值会把用户最新选择冲掉，因此冲突时留新、旧值留痕备查。
 */
object MigrationConflict {

    /** 冲突裁决封闭族。 */
    sealed interface Outcome {

        /** 新值优先：保留 [newValue]，[oldValue] 仅留痕不回写。 */
        data class KeptNew(
            val key: String,
            val oldValue: SettingValue,
            val newValue: SettingValue,
        ) : Outcome

        /** 新键无现值：旧值接管补入；与回填件结论一致，供上层统一留痕。 */
        data class TakenOver(val key: String, val oldValue: SettingValue) : Outcome
    }

    /**
     * 裁决一个键的新旧取舍。
     *
     * @param key 新键全限定名。
     * @param oldValue 旧快照迁来的值；null 表示旧侧无值。
     * @param newValue 当前新快照的值；null 表示新侧缺值。
     * @return 裁决结论；两侧都无值时返回 null，不留空结论痕迹。
     */
    fun resolve(key: String, oldValue: SettingValue?, newValue: SettingValue?): Outcome? {
        return when {
            // 两侧都有值才算冲突：旧值入痕，新值保留。
            oldValue != null && newValue != null -> Outcome.KeptNew(key, oldValue, newValue)
            // 只有旧值：旧值接管补入，交回填件落地。
            oldValue != null -> Outcome.TakenOver(key, oldValue)
            else -> null
        }
    }
}
