package io.legado.app.core.syncquota.quota

/**
 * 配额总台账：按 [QuotaKind] 分别计量、互不占用；纯函数扣减，返回新台账 + 裁决回执。
 * 纯 JVM：不读系统钟、不记日志、不产生 IO；时间若需留痕由上层入参。
 */
class QuotaLedger private constructor(
    private val budgets: Map<QuotaKind, QuotaBudget>,
) {
    /** 某类型当前台账；未配置类型按禁用空台账兜底，避免缺键异常。 */
    fun budgetOf(kind: QuotaKind): QuotaBudget = budgets[kind] ?: QuotaBudget.fresh(kind, 0)

    /** 全部类型余量快照；未配置类型余量 0，便于上层一次对账。 */
    fun remainingMap(): Map<QuotaKind, Int> =
        QuotaKind.entries.associateWith { budgetOf(it).remaining }

    /**
     * 申请 [requested] 条 [kind] 写入。
     *
     * @param kind 对象类型。
     * @param requested 申请条数；必须为正。
     * @return 新台账 + 裁决；拒绝分支台账保持不变。
     */
    fun grant(kind: QuotaKind, requested: Int): Pair<QuotaLedger, QuotaVerdict> {
        require(requested > 0) { "requested 必须为正，实际 $requested" }
        val current = budgetOf(kind)
        when {
            current.disabled -> return this to QuotaVerdict.RejectedDisabled(
                kind = kind,
                requested = requested,
                reason = "配额为 0，类型禁用",
            )
            !current.fits(requested) -> return this to QuotaVerdict.RejectedOverLimit(
                kind = kind,
                requested = requested,
                remaining = current.remaining,
                used = current.used,
                reason = "余量 ${current.remaining} 不足申请 $requested",
            )
            else -> {
                val next = current.consume(requested)
                val nextLedger = QuotaLedger(budgets + (kind to next))
                return nextLedger to QuotaVerdict.Accepted(
                    kind = kind,
                    requested = requested,
                    usedAfter = next.used,
                    remaining = next.remaining,
                )
            }
        }
    }

    companion object {
        /** 按类型上限配置建账；limit 为 0 的类型直接置禁用。 */
        fun configure(limits: Map<QuotaKind, Int>): QuotaLedger {
            val budgets = QuotaKind.entries.associateWith { kind ->
                QuotaBudget.fresh(kind, limits[kind] ?: 0)
            }
            return QuotaLedger(budgets)
        }

        /** 全禁用空账：未配置类型一律 0 配额，作为缺省兜底。 */
        fun empty(): QuotaLedger = configure(emptyMap())
    }
}
