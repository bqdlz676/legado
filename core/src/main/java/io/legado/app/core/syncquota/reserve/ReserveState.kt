package io.legado.app.core.syncquota.reserve

/**
 * 预占会话三段状态：Held 预占中 → Committed 已提交 / Released 主动释放；Expired 超时回收。
 * 为什么 Expired 单列：超时回收是台账自动推进，与主动释放的来源不同，对账时要能区分。
 */
enum class ReserveState {
    /** 已预占未提交：占用额度，等待提交或释放。 */
    Held,

    /** 已提交：预占转为正式用量，不可再释放。 */
    Committed,

    /** 主动释放：预占额度退回。 */
    Released,

    /** 超时回收：超过 TTL 未提交，台账自动收回。 */
    Expired,
}
