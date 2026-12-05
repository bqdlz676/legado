package io.legado.app.core.port

import kotlin.ranges.LongRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DuckWindowPort] 契约单测（纯 JVM，零平台依赖）。
 *
 * 用测试内私有内存桩实现接口，钉住 ducking 时间窗的区间口径、冲突仲裁与参数顺序 / 单位；
 * 不锁生产实现。断言分组：正常 5 条 / 边界 5 条 / 单位与参数顺序 5 条。
 */
class DuckWindowPortTest {

    /** 内存桩：登记起点与时长，不接触平台时钟 / 播放器。 */
    private class FakeDuck : DuckWindowPort {
        val calls = mutableListOf<Pair<Long, Long>>()

        override fun duckWindow(atMs: Long, ms: Long): LongRange {
            calls += atMs to ms
            val safeMs = if (ms <= 0L) DuckWindowPort.MIN_WINDOW_MS else ms
            return LongRange(atMs, atMs + safeMs - 1)
        }
    }

    // ---- 正常口径 ----

    @Test
    fun `window range starts at given timestamp`() {
        val port = FakeDuck()
        val range = port.duckWindow(1_000L, 300L)
        assertEquals(1_000L, range.first)
    }

    @Test
    fun `window end is start plus duration minus one`() {
        val port = FakeDuck()
        val range = port.duckWindow(1_000L, 300L)
        // 闭区间视图：末点 = atMs + ms - 1（半开语义 [atMs, atMs+ms)）。
        assertEquals(1_299L, range.last)
    }

    @Test
    fun `arbiter allows window without stage conflict`() {
        val window = LongRange(1_000L, 1_299L)
        val stage = listOf(LongRange(2_000L, 2_500L))
        assertEquals(DuckSlot.Allowed, DuckWindowArbiter.resolve(window, stage))
    }

    @Test
    fun `arbiter reserves window when stage window overlaps`() {
        val window = LongRange(1_000L, 1_299L)
        val stage = listOf(LongRange(1_200L, 1_500L))
        assertEquals(DuckSlot.StageReserved, DuckWindowArbiter.resolve(window, stage))
    }

    @Test
    fun `two disjoint windows stay isolated`() {
        val port = FakeDuck()
        val first = port.duckWindow(100L, 200L)
        val second = port.duckWindow(1_000L, 200L)
        assertFalse(DuckWindowArbiter.overlaps(first, second))
    }

    // ---- 边界口径 ----

    @Test
    fun `non positive duration converges to minimum window`() {
        val port = FakeDuck()
        val range = port.duckWindow(500L, 0L)
        assertEquals(DuckWindowPort.MIN_WINDOW_MS.toInt(), range.last - range.first + 1)
    }

    @Test
    fun `empty stage list resolves to allowed`() {
        val window = LongRange(1_000L, 1_299L)
        assertEquals(DuckSlot.Allowed, DuckWindowArbiter.resolve(window, emptyList()))
    }

    @Test
    fun `adjacent touching ranges do not overlap`() {
        val a = LongRange(100L, 199L)
        val b = LongRange(200L, 299L)
        assertFalse(DuckWindowArbiter.overlaps(a, b))
    }

    @Test
    fun `duck unknown empty context does not throw`() {
        val port = FakeDuck()
        var threw = false
        try {
            port.duckWindow(0L, 300L)
        } catch (e: Throwable) {
            threw = true
        }
        assertFalse(threw)
    }

    @Test
    fun `repeated window query is stable`() {
        val port = FakeDuck()
        assertEquals(port.duckWindow(777L, 120L), port.duckWindow(777L, 120L))
    }

    // ---- 单位与参数顺序 ----

    @Test
    fun `argument order is atMs then ms`() {
        val port = FakeDuck()
        port.duckWindow(1_500L, 250L)
        val (atMs, ms) = port.calls.last()
        assertEquals(1_500L, atMs)
        assertEquals(250L, ms)
    }

    @Test
    fun `atMs is a monotonic millisecond timestamp`() {
        val port = FakeDuck()
        port.duckWindow(9_000L, 100L)
        // 契约：起点为毫秒时间戳，不是帧号、不是秒偏移。
        val atMs = port.calls.last().first
        assertTrue(atMs >= 0L)
        assertEquals(9_000L, atMs)
    }

    @Test
    fun `ms is a positive millisecond duration`() {
        val port = FakeDuck()
        port.duckWindow(2_000L, 300L)
        val ms = port.calls.last().second
        // 契约：时长为毫秒口径；300 表示 300ms，不是 300s、不是 300 帧。
        assertEquals(300L, ms)
        assertTrue(ms > 0L)
    }

    @Test
    fun `resolve takes window and stage window list`() {
        val window = LongRange(10L, 99L)
        val stage = listOf(LongRange(200L, 299L))
        val slot = DuckWindowArbiter.resolve(window, stage)
        assertTrue(slot is DuckSlot)
        assertEquals(DuckSlot.Allowed, slot)
    }

    @Test
    fun `duckWindow returns a LongRange`() {
        val port = FakeDuck()
        val range = port.duckWindow(3_000L, 200L)
        assertTrue(range is LongRange)
        assertEquals(3_000L, range.first)
    }
}
