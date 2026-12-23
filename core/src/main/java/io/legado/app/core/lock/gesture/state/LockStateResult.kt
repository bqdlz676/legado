package io.legado.app.core.lock.gesture.state

/**
 * 锁态迁移封闭结论（W625）。
 *
 * 〔本件定位〕合法转移落 [Transitioned]，非法转移落 [Rejected]：非法时当前态不改写，
 * 并留拒绝原因；禁 null 兜底、禁静默改态。
 */
sealed interface LockStateResult {

    /** 判定依据（回源描述，不参与下游算账）。 */
    val reason: String

    /** 合法转移：from → to。 */
    data class Transitioned(
        val from: LockFace,
        val to: LockFace,
        override val reason: String,
    ) : LockStateResult

    /** 非法转移：状态保持 [current]，不改写。 */
    data class Rejected(
        val current: LockFace,
        override val reason: String,
    ) : LockStateResult
}
