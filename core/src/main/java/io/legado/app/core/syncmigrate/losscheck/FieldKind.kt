package io.legado.app.core.syncmigrate.losscheck

/**
 * 迁移校验的字段类型口径：布尔 / 整数 / 长整数 / 字符串 / 列表 / 映射 / 任意。
 *
 * 为什么外露枚举而不是反射 `::class`：纯 JVM 内核不碰反射，类型分派交给 when 穷尽检查；
 * 「任意」仅用于不卡类型的可选项，必填字段不应挂任意型。
 */
enum class FieldKind {
    /** 布尔值。 */
    Bool,

    /** 32 位整数。 */
    Int,

    /** 64 位长整数。 */
    Long,

    /** 字符串。 */
    String,

    /** 列表（List<*>）。 */
    List,

    /** 键值映射（Map<*, *>）。 */
    Map,

    /** 任意非空值；不卡具体形态。 */
    Any;

    /** 判断入参值是否符合本型；null 不算命中（缺失由必填口径另判）。 */
    fun matches(value: Any?): Boolean = when (this) {
        Bool -> value is Boolean
        Int -> value is Int
        Long -> value is Long
        String -> value is String
        List -> value is List<*>
        Map -> value is Map<*, *>
        Any -> value != null
    }

    /** 实际值的类型名，供类型不符留痕展示；null 记为 null。 */
    fun actualName(value: Any?): String = when (value) {
        null -> "null"
        is Boolean -> "Bool"
        is Int -> "Int"
        is Long -> "Long"
        is String -> "String"
        is List<*> -> "List"
        is Map<*, *> -> "Map"
        else -> "Other"
    }
}
