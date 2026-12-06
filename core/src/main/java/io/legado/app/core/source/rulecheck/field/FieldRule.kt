package io.legado.app.core.source.rulecheck.field

/**
 * 单条字段校验规则声明（不可变数据件）。
 *
 * @param key 字段名；空键属于规则配置脏数据，校验时单列 EMPTY_KEY，不参与互斥统计。
 * @param type 目标类型口径，见 [FieldType]。
 * @param required 为 true 时缺失或仅空白即报必填缺失。
 * @param mutexGroup 互斥组名：同组内至多一个字段命中非空；null 表示不参与互斥。
 * @param description 人类可读的字段说明，仅留档，不参与判定。
 */
data class FieldRule(
    val key: String,
    val type: FieldType,
    val required: Boolean,
    val mutexGroup: String? = null,
    val description: String = "",
)
