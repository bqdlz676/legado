package io.legado.app.core.settings.items.model

/**
 * 单个设置项：键 + 当前值 + 默认值 + 是否被用户改过（纯 JVM 不可变）。
 *
 * 为什么保留「是否被改过」：回落默认、依赖重置、迁移补缺三条路径都要区分「出厂默认」与
 * 「用户主动设成了默认值」；若只存当前值，后者会被误判成未配置，下次又被重置一遍。
 *
 * @param key 项键；其 [SettingKey.type] 是 current / default 的类型基准。
 * @param current 当前生效值；类型必须与 [key] 一致。
 * @param default 出厂默认值；类型必须与 [key] 一致。
 * @param overridden true 表示当前值来自用户写入（含被设成默认值）；false 表示仍是默认态。
 */
data class SettingItem(
    val key: SettingKey,
    val current: SettingValue,
    val default: SettingValue,
    val overridden: Boolean,
) {
    init {
        // 类型不符是接线错误，构造期拒绝；脏值解析回落归 rule 层 [SettingCoerce]，两者不混。
        require(current.type == key.type) {
            "current 类型与键不符: key=${key.path}, current=${current.type}"
        }
        require(default.type == key.type) {
            "default 类型与键不符: key=${key.path}, default=${default.type}"
        }
    }

    /** 当前值是否等于默认值（内容比较，与 [overridden] 无关：用户可主动设成默认）。 */
    fun isDefault(): Boolean = current == default

    /**
     * 写入新值；返回新项，[overridden] 置 true。
     * 类型校验必须在这里再做一遍：`copy` 不走构造器的 init，绕过就会把错型值塞进当前值，
     * 让下游 `when` 分派落空。
     */
    fun set(newValue: SettingValue): SettingItem {
        require(newValue.type == key.type) {
            "新值类型与键不符: key=${key.path}, new=${newValue.type}"
        }
        return copy(current = newValue, overridden = true)
    }

    /** 重置回默认值；[overridden] 归 false。依赖关闭走重置策略时由 rule 层调用本件。 */
    fun reset(): SettingItem = copy(current = default, overridden = false)
}
