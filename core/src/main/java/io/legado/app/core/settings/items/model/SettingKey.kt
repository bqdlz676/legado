package io.legado.app.core.settings.items.model

/**
 * 设置键：分组 · 名 · 类型 的不可变三元组（纯 JVM，零平台依赖）。
 *
 * 为什么禁空串：同步 / 迁移 / 检索三条路径都按键名流转，空名无法回源定位；构造期即拒绝，
 * 比坏值流到下游再被当成「未知键」更早、排查成本更低。类型随键走，取值、校验、归一三层
 * 都不用再从字段名反推应该是数字还是布尔。
 *
 * @param group 分组标识（非空白）；与 [SettingGroup.id] 对齐。
 * @param name 组内项名（非空白）；组内不得重名，重名由 [SettingGroup] 拒绝。
 * @param type 该键承载的值类型；与 [SettingValue.type] 必须一致，由 [SettingItem] 构造校验。
 */
data class SettingKey(
    val group: String,
    val name: String,
    val type: SettingType,
) {
    init {
        // 空白与空串同属非法：trim 后判空，避免「全角空格」绕过校验。
        require(group.isNotBlank()) { "SettingKey.group 禁空白: [$group]" }
        require(name.isNotBlank()) { "SettingKey.name 禁空白: [$name]" }
    }

    /** 全限定名：`group.name`；落库 Map 的键用它，避免跨组同名相撞。 */
    val path: String get() = "$group.$name"

    companion object {
        /**
         * 从全限定名 `group.name` 反拆；段不足、点在首尾、任一段空白均返回 null，不抛异常。
         * 为什么不抛：解析对象来自旧备份 / 手工配置，坏串走封闭回落路径，不让入口崩。
         */
        fun parse(path: String, type: SettingType): SettingKey? {
            val idx = path.indexOf('.')
            if (idx <= 0 || idx == path.length - 1) return null
            val g = path.substring(0, idx)
            val n = path.substring(idx + 1)
            if (g.isBlank() || n.isBlank()) return null
            return SettingKey(g, n, type)
        }
    }
}
