package io.legado.app.core.host.progressguard

/**
 * 守卫计数只读快照（四桶冻结一帧，外部改不动内部累计）。
 *
 * @property accepted 被采纳落表的判定数（含同位置幂等刷新）。
 * @property stale 时刻倒退被拦的次数。
 * @property regress 位置倒退被拦的次数。
 * @property future 时刻超前被拦的次数。
 */
data class GuardStatsSnapshot(
    val accepted: Int,
    val stale: Int,
    val regress: Int,
    val future: Int,
)

/**
 * 守卫计数累加器（不可变值语义；[bump] 返回新实例，不就地改）。
 *
 * 为什么与判定分离：统计只做累计上报，不参与守卫迁移，避免「为了统计好看」
 * 反过来改判定规则。NoBook 不入四桶——快照契约固定 accepted/stale/regress/future。
 */
class ProgressGuardStats(
    val accepted: Int = 0,
    val stale: Int = 0,
    val regress: Int = 0,
    val future: Int = 0,
) {

    /**
     * 登记一次守卫判定：按 [decision.reason] 分桶 +1，返回新实例。
     * [GuardReason.NoBook] 无对应桶，原样返回。
     */
    fun bump(decision: GuardDecision): ProgressGuardStats = when (decision.reason) {
        GuardReason.Ok -> copy(accepted = accepted + 1)
        GuardReason.Stale -> copy(stale = stale + 1)
        GuardReason.Regress -> copy(regress = regress + 1)
        GuardReason.FutureStamped -> copy(future = future + 1)
        GuardReason.NoBook -> this
    }

    /** 只读快照：四桶计数冻结一帧，供上层观测打点。 */
    fun snapshot(): GuardStatsSnapshot = GuardStatsSnapshot(accepted, stale, regress, future)

    /**
     * 合并两个统计实例：逐桶相加。结合律成立——
     * `a.merge(b.merge(c))` 与 `a.merge(b).merge(c)` 四桶求和结果相同；
     * [Empty] 为单位元：`Empty.merge(a) == a`，`a.merge(Empty) == a`。
     */
    fun merge(other: ProgressGuardStats): ProgressGuardStats = ProgressGuardStats(
        accepted = accepted + other.accepted,
        stale = stale + other.stale,
        regress = regress + other.regress,
        future = future + other.future,
    )

    private fun copy(
        accepted: Int = this.accepted,
        stale: Int = this.stale,
        regress: Int = this.regress,
        future: Int = this.future,
    ): ProgressGuardStats = ProgressGuardStats(accepted, stale, regress, future)

    companion object {
        /** 空统计：全零，monoid 单位元，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ProgressGuardStats = ProgressGuardStats()
    }
}
