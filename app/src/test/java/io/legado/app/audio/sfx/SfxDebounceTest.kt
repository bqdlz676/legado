package io.legado.app.audio.sfx

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SfxDebounce] 纯 JVM 单测（判定项 B4）。
 *
 * 把守口径：同键最小间隔内重复丢弃、间隔后放行；不同键互不影响；丢弃事件不刷新时间戳；
 * [SfxDebounce.reset] 清表后立刻放行；间隔时长可配置。时钟由注入的假时钟单调推进，
 * 全程不 sleep 真实时间、不依赖 Android。
 */
class SfxDebounceTest {

    /** 假时钟：手动推进毫秒数，替代系统时钟，保证用例毫秒级跑完。 */
    private class FakeClock(var now: Long = 0L) : () -> Long {
        override fun invoke(): Long = now
    }

    @Test
    fun `同键零毫秒放行，间隔内重复触发丢弃`() {
        val clock = FakeClock(0L)
        val debounce = SfxDebounce(nowMsSupplier = clock)

        assertTrue("0ms 首次触发放行", debounce.shouldAllow("tap"))
        assertFalse("同一时刻重复触发丢弃", debounce.shouldAllow("tap"))
    }

    @Test
    fun `三十毫秒落在间隔内丢弃`() {
        val clock = FakeClock(0L)
        val debounce = SfxDebounce(nowMsSupplier = clock)
        debounce.shouldAllow("tap")

        clock.now = 30L
        assertFalse("30ms < 60ms 丢弃", debounce.shouldAllow("tap"))
    }

    @Test
    fun `六十一毫秒超出间隔放行`() {
        val clock = FakeClock(0L)
        val debounce = SfxDebounce(nowMsSupplier = clock)
        debounce.shouldAllow("tap")

        clock.now = 61L
        assertTrue("61ms > 60ms 放行", debounce.shouldAllow("tap"))
    }

    @Test
    fun `不同键各自独立计时互不影响`() {
        val clock = FakeClock(0L)
        val debounce = SfxDebounce(nowMsSupplier = clock)

        assertTrue(debounce.shouldAllow("tab"))
        assertTrue("B 键在 A 键刚放行的同一时刻仍可放行", debounce.shouldAllow("bubble"))

        clock.now = 30L
        assertFalse(debounce.shouldAllow("tab"))
        assertFalse("B 键按自身间隔独立丢弃", debounce.shouldAllow("bubble"))

        clock.now = 61L
        assertTrue(debounce.shouldAllow("tab"))
        assertTrue("B 键按自身间隔独立放行", debounce.shouldAllow("bubble"))
    }

    @Test
    fun `丢弃事件不刷新时间戳，窗口锚定上一次放行时刻`() {
        val clock = FakeClock(0L)
        val debounce = SfxDebounce(nowMsSupplier = clock)
        debounce.shouldAllow("tap")

        clock.now = 30L
        assertFalse(debounce.shouldAllow("tap"))
        clock.now = 31L
        assertFalse(debounce.shouldAllow("tap"))

        // 距上一次放行 61ms：若丢弃事件刷新过时间戳，此刻仍在 60ms 窗口内。
        clock.now = 61L
        assertTrue("窗口从上次放行起算，61ms 放行", debounce.shouldAllow("tap"))
    }

    @Test
    fun `reset 清表后同键立刻放行`() {
        val clock = FakeClock(0L)
        val debounce = SfxDebounce(nowMsSupplier = clock)
        debounce.shouldAllow("tap")

        clock.now = 30L
        assertFalse(debounce.shouldAllow("tap"))

        debounce.reset()
        clock.now = 30L
        assertTrue("reset 后无间隔限制，立刻放行", debounce.shouldAllow("tap"))
    }

    @Test
    fun `自定义间隔生效`() {
        val clock = FakeClock(0L)
        val debounce = SfxDebounce(intervalMs = 100L, nowMsSupplier = clock)
        debounce.shouldAllow("tap")

        clock.now = 61L
        assertFalse("100ms 间隔下 61ms 丢弃", debounce.shouldAllow("tap"))
        clock.now = 100L
        assertTrue("100ms 间隔下 100ms 放行", debounce.shouldAllow("tap"))
    }
}
