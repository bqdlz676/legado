package io.legado.app.core.settings.store

/**
 * 配置格式版本号：major 不兼容升级走迁移链，minor 兼容增补不动键名。
 */
data class SettingsVersion(val major: Int, val minor: Int)

/**
 * 旧版偏好迁移器（纯 JVM 纯函数，不读盘不联网）。
 *
 * 〔旧键 → 新键 改名映射〕
 * | 旧键              | 新键               | 说明                     |
 * |-------------------|--------------------|--------------------------|
 * | fontSize          | fontScale          | 字号命名由「大小」改「倍率」 |
 * | nightMode         | autoNight          | 夜间开关语义改为自动开关   |
 * | keepScreenOnFlag  | keepScreenOn       | 去掉 Flag 后缀            |
 *
 * 迁移规则：
 * 1. 仅主版本升级（to.major > from.major）才做键名迁移；同主版本视为兼容，原样返回。
 * 2. 主版本回退（to.major < from.major）不做反向迁移，原样保留，避免降级后数据丢失。
 * 3. 未知旧键原样保留：映射表外的键不猜、不删、不改。
 * 4. 改名后若新键在旧 Map 中已存在，保留已有新键值，不用旧值覆盖。
 */
object SettingsMigrator {

    /** 旧键 → 新键改名表；新增迁移条目在此登记并补对应测试。 */
    val RENAME_MAP: Map<String, String> = mapOf(
        "fontSize" to "fontScale",
        "nightMode" to "autoNight",
        "keepScreenOnFlag" to "keepScreenOn",
    )

    /**
     * 把 [old] 从 [from] 版本迁到 [to] 版本；返回新 Map，不改入参。
     * 主版本未升或回退时直接返回原内容副本。
     */
    fun migrate(
        old: Map<String, String>,
        from: SettingsVersion,
        to: SettingsVersion,
    ): Map<String, String> {
        if (to.major <= from.major) return old.toMap()
        val result = mutableMapOf<String, String>()
        for ((key, value) in old) {
            val renamed = RENAME_MAP[key]
            if (renamed != null) {
                // 新键已存在时保留已有值，旧值不覆盖。
                result.putIfAbsent(renamed, value)
            } else {
                result[key] = value
            }
        }
        return result
    }
}
