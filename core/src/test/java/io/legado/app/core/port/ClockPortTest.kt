package io.legado.app.core.port

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

/**
 * [ClockPort] 契约语义单测（纯 JVM，零 Android / ui 依赖）。
 *
 * 本端口只有方法签名、无默认实现：本测试钉的是 KDoc 契约语义，不锁生产实现；
 * 下面的 [FixedClock] 仅是接契约的测试缝 Fake，不是生产件。每条断言上方回源
 * ClockPort.kt 的真实文件:行号。
 */
class ClockPortTest {

    /** 测试缝 Fake：按 KDoc「测试实现返回固定值」在内存固定一个 epoch 毫秒。 */
    private class FixedClock(private val millis: Long) : ClockPort {
        override fun nowMillis(): Long = millis
    }

    @Test
    fun `nowMillis returns epoch millis as non null Long`() {
        // 依据：ClockPort.kt:12 —— `fun nowMillis(): Long`；ClockPort.kt:11 ——「当前时刻（epoch 毫秒）」
        val clock: ClockPort = FixedClock(1_700_000_000_000L)
        val now = clock.nowMillis()
        assertNotNull(now)
        assertEquals(1_700_000_000_000L, now)
    }

    @Test
    fun `fixed test clock keeps the same fixed value on repeated calls`() {
        // 依据：ClockPort.kt:11 ——「测试实现返回固定值」；ClockPort.kt:8 ——「测试实现走内存固定值」
        val clock: ClockPort = FixedClock(1_700_000_000_000L)
        assertEquals(clock.nowMillis(), clock.nowMillis())
        assertEquals(1_700_000_000_000L, clock.nowMillis())
    }

    @Test
    fun `port is swappable through the interface`() {
        // 依据：ClockPort.kt:4 ——「副作用端口，实现可换」；ClockPort.kt:7-8 —— 把「取当前时刻」抽象出去
        val clock: ClockPort = FixedClock(1_700_000_000_001L)
        // 以接口类型持有并调用，不得抛异常；可换性即体现在这里。
        assertEquals(1_700_000_000_001L, clock.nowMillis())
    }
}
