package io.legado.app.core.lock.gesture.throttle

/**
 * 冷却计数快照与归约结论（W625）。
 *
 * 〔本件定位〕把计数器、退避窗口、时间窗判定收口成不可变快照；失败 / 成功两个归约
 * 入口为纯函数推进状态，成功清零、失败按阈值进冷却。
 */
data class CooldownSnapshot(

    /** 连续失败计数器快照。 */
    val counter: FailureCounter,

    /** 冷却截止时刻毫秒；0 表示无在途冷却。 */
    val cooldownUntilMs: Long,

    /** 最近一次裁决原因（回源描述）。 */
    val reason: String,
) {
    companion object {

        /** 初始快照：零失败、无冷却。 */
        fun idle(): CooldownSnapshot =
            CooldownSnapshot(FailureCounter(0), 0L, "初始态：无连败、无在途冷却")

        /**
         * 记一次失败归约：计数 +1；达阈值则按退避策略开出冷却窗。
         *
         * @param prev 上一快照
         * @param nowMs 当前时刻毫秒（注入）
         */
        fun applyFailure(prev: CooldownSnapshot, nowMs: Long): CooldownSnapshot {
            val nextCounter = prev.counter.recordFailure()
            if (!CooldownPolicy.isCoolingDue(nextCounter.count)) {
                return CooldownSnapshot(
                    counter = nextCounter,
                    cooldownUntilMs = 0L,
                    reason = "连败 ${nextCounter.count} 次，未达冷却阈值 ${CooldownPolicy.FAILURE_THRESHOLD}",
                )
            }
            val window = CooldownPolicy.cooldownWindowMs(nextCounter.count)
            return CooldownSnapshot(
                counter = nextCounter,
                cooldownUntilMs = nowMs + window,
                reason = "连败 ${nextCounter.count} 次达冷却阈值，进入 ${window}ms 冷却窗",
            )
        }

        /**
         * 记一次成功归约：连败清零、在途冷却作废。
         * 〔为何成功即清冷却〕成功证明身份核验通过，连败链不再有约束力；保留旧冷却
         * 会把已解锁用户误拦在等待窗内。
         */
        fun applySuccess(prev: CooldownSnapshot): CooldownSnapshot =
            CooldownSnapshot(
                counter = FailureCounter(0),
                cooldownUntilMs = 0L,
                reason = "核验成功：连败计数清零，在途冷却作废",
            )
    }

    /** 当前是否在冷却窗内（委托纯时间窗判定）。 */
    fun inCooldown(nowMs: Long): Boolean =
        CooldownClock.isInCooldown(cooldownUntilMs, nowMs)

    /** 剩余冷却毫秒（委托纯时间窗判定，负值归 0）。 */
    fun remaining(nowMs: Long): Long =
        CooldownClock.remainingMs(cooldownUntilMs, nowMs)
}
