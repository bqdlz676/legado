package io.legado.app.core.syncquota.quota

/**
 * 配额裁决回执（sealed）：接受 / 超限拒绝 / 禁用拒绝。
 * 为什么超限与禁用分态：禁用是配置态（0 配额），超限是容量态，上层处置与提示口径不同。
 */
sealed class QuotaVerdict {
    /** 申请的对象类型。 */
    abstract val kind: QuotaKind

    /** 本次申请条数。 */
    abstract val requested: Int

    /** 裁决后余量；禁用恒 0，超限为拒绝前余量。 */
    abstract val remaining: Int

    /** 接受：扣减后余量 [remaining]，[usedAfter] 为扣减后用量。 */
    data class Accepted(
        override val kind: QuotaKind,
        override val requested: Int,
        val usedAfter: Int,
        override val remaining: Int,
    ) : QuotaVerdict()

    /** 超限拒绝：未扣减，[remaining] 为当前余量，[used] 为当前用量，[reason] 说明缺口。 */
    data class RejectedOverLimit(
        override val kind: QuotaKind,
        override val requested: Int,
        override val remaining: Int,
        val used: Int,
        val reason: String,
    ) : QuotaVerdict()

    /** 禁用拒绝：该类型配额为 0，余量恒 0。 */
    data class RejectedDisabled(
        override val kind: QuotaKind,
        override val requested: Int,
        val reason: String,
    ) : QuotaVerdict() {
        override val remaining: Int get() = 0
    }
}
