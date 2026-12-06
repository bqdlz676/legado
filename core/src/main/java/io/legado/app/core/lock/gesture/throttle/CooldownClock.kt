package io.legado.app.core.lock.gesture.throttle

/**
 * 冷却时间窗纯判定（W625 · nowMs 由入参注入，禁读系统钟）。
 *
 * 〔职责边界〕只做「当前时刻是否落在冷却窗内」的比较：冷却截止时刻与当前时刻都由
 * 调用方传入；剩余量不返回负值，时间戳回退按窗已过处理，不抛异常。
 */
object CooldownClock {

    /**
     * 是否仍在冷却窗内。
     *
     * @param cooldownUntilMs 冷却截止时刻毫秒；≤0 表示无在途冷却
     * @param nowMs 当前时刻毫秒（注入）
     */
    fun isInCooldown(cooldownUntilMs: Long, nowMs: Long): Boolean {
        if (cooldownUntilMs <= 0L) return false
        return nowMs < cooldownUntilMs
    }

    /** 剩余冷却毫秒；已出窗或无在途冷却归 0，不返回负值。 */
    fun remainingMs(cooldownUntilMs: Long, nowMs: Long): Long {
        if (cooldownUntilMs <= 0L) return 0L
        val left = cooldownUntilMs - nowMs
        return if (left > 0L) left else 0L
    }

    /** 冷却是否已结束：截止时刻已到或无在途冷却。 */
    fun hasElapsed(cooldownUntilMs: Long, nowMs: Long): Boolean =
        !isInCooldown(cooldownUntilMs, nowMs)
}
