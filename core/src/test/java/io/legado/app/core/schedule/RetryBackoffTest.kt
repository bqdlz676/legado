package io.legado.app.core.schedule

import io.legado.app.core.schedule.JitterPort
import io.legado.app.core.schedule.RetryBackoff
import io.legado.app.core.schedule.BackoffPolicy
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [RetryBackoff] 退避策略单测（纯 JVM，随机源注入固定缝）。
 *
 * 断言回源生产件 KDoc：指数退避、上限截断、等量抖动上下界、负次数兜底、零基数兜底；
 * 固定随机源下断言精确毫秒值，每条标注改坏推演。
 */
class RetryBackoffTest {

    /** 测试缝 Fake：返回固定抖动单位 [unit]，不接平台 Random。 */
    private class FixedJitter(private val unit: Double) : JitterPort {
        override fun nextUnit(): Double = unit
    }

    private val policy = BackoffPolicy(baseDelayMs = 1_000L, maxDelayMs = 5_000L, factor = 2.0, jitterRatio = 0.2)

    @Test
    fun `首次退避基数乘抖动下界与上界`() {
        // 红点：抖动区间公式写反 / 比例系数错，800 与 1000 两处精确断言会红。
        assertEquals(800L, RetryBackoff.nextDelayMs(0, policy, FixedJitter(0.0)))
        assertEquals(1_000L, RetryBackoff.nextDelayMs(0, policy, FixedJitter(1.0)))
    }

    @Test
    fun `第二次退避按指数因子翻倍`() {
        // 红点：指数因子未参与幂运算，1600 下界断言会红。
        assertEquals(1_600L, RetryBackoff.nextDelayMs(1, policy, FixedJitter(0.0)))
        assertEquals(2_000L, RetryBackoff.nextDelayMs(1, policy, FixedJitter(1.0)))
    }

    @Test
    fun `退避延迟截断到上限抖动随上限缩放`() {
        // 红点：上限截断漏掉、或截断后抖动仍按原始值算，1200 / 1500 断言会红。
        val capped = BackoffPolicy(baseDelayMs = 1_000L, maxDelayMs = 1_500L, factor = 2.0, jitterRatio = 0.2)
        assertEquals(1_200L, RetryBackoff.nextDelayMs(2, capped, FixedJitter(0.0)))
        assertEquals(1_500L, RetryBackoff.nextDelayMs(2, capped, FixedJitter(1.0)))
    }

    @Test
    fun `抖动占比为零退化为纯指数退避`() {
        // 反例必失败用例：ratio=0 仍乘随机因子，固定随机源下两次结果应不同，本用例红。
        val plain = BackoffPolicy(1_000L, 5_000L, factor = 2.0, jitterRatio = 0.0)
        assertEquals(2_000L, RetryBackoff.nextDelayMs(1, plain, FixedJitter(0.0)))
        assertEquals(2_000L, RetryBackoff.nextDelayMs(1, plain, FixedJitter(1.0)))
    }

    @Test
    fun `边界一负失败次数按第零次处理`() {
        // 红点：负次数未兜底参与幂运算产生 NaN / 负值，800 断言会红。
        assertEquals(800L, RetryBackoff.nextDelayMs(-3, policy, FixedJitter(0.0)))
    }

    @Test
    fun `边界二零基数退避延迟恒为零`() {
        // 红点：零基数仍按因子放大，0 断言会红。
        val zeroBase = BackoffPolicy(baseDelayMs = 0L, maxDelayMs = 1_000L)
        assertEquals(0L, RetryBackoff.nextDelayMs(2, zeroBase, FixedJitter(0.5)))
    }

    @Test
    fun `下一次尝试时刻为失败时刻加退避延迟`() {
        // 红点：时刻合成漏掉失败时刻或加错延迟，5800 断言会红。
        val at = RetryBackoff.nextAttemptAt(5_000L, 0, policy, FixedJitter(0.0))
        assertEquals(5_800L, at)
    }

    @Test
    fun `边界三随机单位越界被夹取到零与一`() {
        // 红点：单位未 clamp 穿出 [0,1] 导致延迟越出抖动区间，800 / 1000 断言会红。
        assertEquals(800L, RetryBackoff.nextDelayMs(0, policy, FixedJitter(-2.0)))
        assertEquals(1_000L, RetryBackoff.nextDelayMs(0, policy, FixedJitter(3.0)))
    }
}
