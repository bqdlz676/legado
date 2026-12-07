package io.legado.app.core.syncquota.quota

/**
 * 单类型配额台账（不可变）：已用量 + 上限。
 * 为什么不可变：台账每次扣减返回新实例，历史快照可回放，单测可逐版本比对口径。
 *
 * @param kind 计量对象类型。
 * @param used 已用量（条）；不得为负。
 * @param limit 配额上限（条）；0 表示该类型禁用，负值按非法入参拒绝。
 */
data class QuotaBudget(
    val kind: QuotaKind,
    val used: Int,
    val limit: Int,
) {
    /** 配额为 0 视为禁用：禁用类型不接受任何写入，与「上限已满」在裁决层区分开。 */
    val disabled: Boolean get() = limit == 0

    /** 剩余余量：禁用或超用均归 0，不出现负余量误导上层。 */
    val remaining: Int get() = if (disabled) 0 else (limit - used).coerceAtLeast(0)

    /** 是否已达上限：禁用也算满，拒绝分支统一走拒绝裁决。 */
    val exhausted: Boolean get() = disabled || used >= limit

    /** 本次申请 [requested] 条是否放得下；requested 非正由台账层在 grant 处拒绝。 */
    fun fits(requested: Int): Boolean = !disabled && used + requested <= limit

    /** 扣减后新台账；调用前必须先过 [fits]，本方法不二次裁决。 */
    fun consume(requested: Int): QuotaBudget = copy(used = used + requested)

    companion object {
        /** 空台账：用量 0；limit 由调用方按类型配置传入，0 即禁用。 */
        fun fresh(kind: QuotaKind, limit: Int): QuotaBudget {
            require(limit >= 0) { "limit 不得为负，实际 $limit" }
            return QuotaBudget(kind = kind, used = 0, limit = limit)
        }
    }
}
