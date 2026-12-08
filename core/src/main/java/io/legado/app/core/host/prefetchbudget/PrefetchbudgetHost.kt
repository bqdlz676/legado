package io.legado.app.core.host.prefetchbudget

/**
 * 预取预算分配宿主（纯 JVM，无 IO、无系统时钟、无协程、无随机）。
 *
 * 分配口径：
 * - 可用内存 = 总可用内存 - 预留内存；原始内存为负或扣减后为负进 Failed；
 * - 档位映射：>=3072 充裕（5 章 / 不压缩）；>=1024 正常（3 章 / 轻压缩）；
 *   >=256 紧张（1 章 / 强压缩）；否则告急（0 章 / 强压缩）；
 * - 紧张与告急档落 Degraded 并留痕 TIERED；其余档位 Ready。
 *
 * 收口取舍：原始内存与预留任一为负进 Failed 留痕；扣减预留后余量为负同样 Failed，扣减后为零不判负；档位阈值按整数 KB 等号归属，贴线归较高一档；紧张 / 告急落 Degraded 并记 TIERED，充裕 / 正常 Ready；nowMs 注入透传，不读系统钟；累计统计不参与判定。
 */
class PrefetchbudgetHost {

    /** 当前分配只读快照（不可变，外部只读）。 */
    var state: AllocateState = AllocateState(0, MemTier.Normal, 0, CompressPolicy.None, 0L, "")
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: AllocateStage = AllocateStage.Empty
        private set

    /** Failed / Degraded 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: AllocateMark = AllocateMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: PrefetchbudgetStats = PrefetchbudgetStats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: AllocateEvent): AllocateState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is AllocateEvent.Allocate -> onAllocate(event.freeMemKb, event.reservedKb, event.nowMs)
            AllocateEvent.Reset -> onReset()
        }
    }

    private fun onAllocate(freeMemKb: Int, reservedKb: Int, nowMs: Long): AllocateState {
        if (freeMemKb < 0 || reservedKb < 0) {
            stage = AllocateStage.Failed
            reason = "内存输入为负：freeMemKb=$freeMemKb, reservedKb=$reservedKb"
            lastMark = AllocateMark.INVALID
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            state = AllocateState(0, MemTier.Normal, 0, CompressPolicy.None, nowMs, reason)
            return state
        }
        val freeKb = freeMemKb - reservedKb
        if (freeKb < 0) {
            stage = AllocateStage.Failed
            reason = "扣减预留后余量为负：freeKb=$freeKb"
            lastMark = AllocateMark.INVALID
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            state = AllocateState(freeKb, MemTier.Normal, 0, CompressPolicy.None, nowMs, reason)
            return state
        }
        val tier = tierOf(freeKb)
        val chapterCap = capOf(tier)
        val policy = policyOf(tier)
        val degraded = tier == MemTier.Tight || tier == MemTier.Critical
        stage = if (degraded) AllocateStage.Degraded else AllocateStage.Ready
        reason = if (degraded) "内存余量受限，压缩预取规模" else ""
        lastMark = if (degraded) AllocateMark.TIERED else AllocateMark.PLAIN
        stats = stats.copy(
            allocatedCount = stats.allocatedCount + 1,
            degradedCount = stats.degradedCount + if (degraded) 1 else 0,
            lastCap = chapterCap,
        )
        state = AllocateState(freeKb, tier, chapterCap, policy, nowMs, reason)
        return state
    }

    private fun tierOf(freeKb: Int): MemTier = when {
        freeKb >= NORMAL_KB -> MemTier.Abundant
        freeKb >= TIGHT_KB -> MemTier.Normal
        freeKb >= CRITICAL_KB -> MemTier.Tight
        else -> MemTier.Critical
    }

    private fun capOf(tier: MemTier): Int = when (tier) {
        MemTier.Abundant -> 5
        MemTier.Normal -> 3
        MemTier.Tight -> 1
        MemTier.Critical -> 0
    }

    private fun policyOf(tier: MemTier): CompressPolicy = when (tier) {
        MemTier.Abundant -> CompressPolicy.None
        MemTier.Normal -> CompressPolicy.Light
        MemTier.Tight -> CompressPolicy.Aggressive
        MemTier.Critical -> CompressPolicy.Aggressive
    }

    private fun onReset(): AllocateState {
        stage = AllocateStage.Empty
        reason = ""
        lastMark = AllocateMark.PLAIN
        state = AllocateState(0, MemTier.Normal, 0, CompressPolicy.None, 0L, "")
        return state
    }
}
