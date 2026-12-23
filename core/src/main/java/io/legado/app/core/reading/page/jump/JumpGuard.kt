package io.legado.app.core.reading.page.jump

/**
 * 跳转并发守卫：跳转中抑制并发，静默期拒绝，[endJump] 释放。
 *
 * 〔口径〕时间由入参 `nowMs` 注入（纯 JVM 不读系统时钟）：
 * - [beginJump]：守卫忙或仍在静默期 → false；否则置忙并记起点，返 true。
 * - [endJump]：释放忙标记，记静默起点；静默期内再 begin 被拒。
 * - [quietMs] 为两次跳转之间的最小间隔；`≤0` 表示无静默期。
 */
class JumpGuard(private val quietMs: Long) {

    private var busy: Boolean = false
    private var quietUntilMs: Long = 0L

    /** 申请进入跳转；忙 / 静默期内拒绝，不抛异常。 */
    fun beginJump(nowMs: Long): Boolean {
        if (busy) return false
        if (nowMs < quietUntilMs) return false
        busy = true
        return true
    }

    /** 结束跳转并进入静默期；可重复调用，后一次覆盖静默起点。 */
    fun endJump(nowMs: Long) {
        busy = false
        quietUntilMs = nowMs + quietMs.coerceAtLeast(0)
    }

    fun isBusy(): Boolean = busy
}
