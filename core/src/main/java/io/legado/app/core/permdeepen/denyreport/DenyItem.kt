package io.legado.app.core.permdeepen.denyreport

/**
 * 单条被拒记录：原因描述符 + 现场样例（触发场景 / 条目名），供聚合件合并计数。
 *
 * 为什么样例单独挂在条目上而不是原因上：同一次原因可能在多个场景触发，
 * 聚合后样例去重保留，便于回源核对是哪些条目撞上了同一类拒绝。
 */
data class DenyItem(
    /** 被拒原因：编码 / 影响面 / 说明三件套。 */
    val reason: DenyReason,
    /** 现场样例：触发本次拒绝的条目名或场景描述；可空白，聚合时不占位。 */
    val sample: String,
)
