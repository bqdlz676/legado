package io.legado.app.core.source.rulecheck.field

/**
 * 校验不通过的原因码；全部为纯枚举，便于上层按码聚合与文案映射。
 * 四类原因互斥：一条明细只挂一个码，避免上层重复统计。
 */
enum class FieldReason {
    /** 必填字段在值表中缺失，或仅为空白。 */
    REQUIRED_MISSING,

    /** 已提供值，但形态不符合目标类型。 */
    TYPE_MISMATCH,

    /** 同一互斥组内命中两个及以上非空字段。 */
    MUTEX_CONFLICT,

    /** 规则自身键名为空，属于规则配置脏数据。 */
    EMPTY_KEY,
}

/**
 * 一条校验明细；不可变。
 *
 * @param reason 原因码
 * @param key 命中字段名；互斥冲突时挂互斥组名，空键时为空串
 * @param detail 人类可读的失败说明，仅用于摘要展示
 */
data class FieldIssue(
    val reason: FieldReason,
    val key: String,
    val detail: String,
)
