package io.legado.app.core.syncmigrate.losscheck

/**
 * 待校验字段规格：字段名 + 分组 + 期望类型 + 是否必填（纯 JVM 不可变）。
 *
 * 为什么分组随规格走而不是校验时再推：按字段分组计数是回执口径的一部分，分组属于字段
 * 本身的归属，写进规格才能让同名字段在不同组各计各的，不串组。
 * 为什么字段名/分组禁空白：空白名既无法回源也无法分组聚合，构造期拦掉。
 *
 * @param field 字段全限定名。
 * @param group 归属分组名；分组计数按它归组。
 * @param kind 期望类型。
 * @param required 是否必填；缺席即硬伤。
 */
data class FieldSpec(
    val field: String,
    val group: String,
    val kind: FieldKind,
    val required: Boolean,
) {
    init {
        require(field.isNotBlank()) { "FieldSpec.field 禁空白: [$field]" }
        require(group.isNotBlank()) { "FieldSpec.group 禁空白: [$group]" }
    }
}
