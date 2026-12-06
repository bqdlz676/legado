package io.legado.app.core.sourcedeepen.toggle

/**
 * 库存中的可启停规则（不可变纯数据，纯 JVM，零平台依赖）。
 *
 * 为什么归 core：批量启停只在给定库存表与选择条件上做纯规则归集；不接视图、
 * 不持久化，落库与刷新由接线层完成。
 *
 * 〔边界口径〕
 * - [id] 为回查键；空白 / 重复 id 的结构性拦截归批量器。
 * - [source] / [group] 为来源与分组筛选键，原样保留，不做归一改写。
 * - [enabled] 为当前启停态；批量动作只改回执快照，不回写入参对象。
 */
data class ToggleRule(
    /** 规则回查键，确定性回查与去重都用它。 */
    val id: String,
    /** 来源标记（站点 / 书源域），来源批量筛选键。 */
    val source: String,
    /** 分组标记（规则类目），分组批量筛选键。 */
    val group: String,
    /** 当前是否启用。 */
    val enabled: Boolean,
)
