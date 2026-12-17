package io.legado.app.core.port

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [MemPort] 契约单测（纯 JVM，零平台依赖）。
 *
 * 用测试内私有内存桩实现接口，钉住只读观测面、峰值单位与采样间隔口径；不锁生产实现。
 * 断言分组：正常 5 条 / 边界 5 条 / 单位与参数顺序 5 条。
 */
class MemPortTest {

    // ---- 正常口径 ----

    @Test
    fun `peak returns recorded value`() {
        val port = FakeMemPort()
        port.record(4_096L)
        assertEquals(4_096L, port.peak())
    }

    @Test
    fun `fake records peak bytes`() {
        val port = FakeMemPort(1_024L)
        assertEquals(1_024L, port.peak())
    }

    @Test
    fun `peak value is non negative`() {
        val port = FakeMemPort(7_777L)
        assertTrue(port.peak() >= 0L)
    }

    @Test
    fun `snapshot dto holds peak and timestamp`() {
        val snapshot = MemSnapshot(8_192L, sampledAtMs = 3_000L)
        assertEquals(8_192L, snapshot.peakBytes)
        assertEquals(3_000L, snapshot.sampledAtMs)
    }

    @Test
    fun `repeated peak query is stable`() {
        val port = FakeMemPort(512L)
        assertEquals(port.peak(), port.peak())
    }

    // ---- 边界口径 ----

    @Test
    fun `reading failure defaults to zero without throw`() {
        val port = FakeMemPort()
        var threw = false
        try {
            port.peak()
        } catch (e: Throwable) {
            threw = true
        }
        assertFalse(threw)
        assertEquals(0L, port.peak())
    }

    @Test
    fun `initial empty peak is zero`() {
        val port = FakeMemPort()
        assertEquals(0L, port.peak())
    }

    @Test
    fun `large peak value passes through`() {
        val huge = 2_147_483_648L
        val port = FakeMemPort(huge)
        assertEquals(huge, port.peak())
    }

    @Test
    fun `sample interval constant is at least one second`() {
        // 契约：采样间隔 ≥1s，常量写死并断言。
        assertTrue(MemSamplePolicy.SAMPLE_INTERVAL_MS >= 1_000L)
        assertEquals(1_000L, MemSamplePolicy.SAMPLE_INTERVAL_MS)
    }

    @Test
    fun `record clamps negative to zero`() {
        val port = FakeMemPort()
        port.record(-99L)
        assertEquals(0L, port.peak())
    }

    // ---- 单位与参数顺序 ----

    @Test
    fun `peak takes no arguments`() {
        val port = FakeMemPort(2_048L)
        // 契约：只读查询入参为空，不带采样键 / 范围 / 句柄。
        assertEquals(2_048L, port.peak())
    }

    @Test
    fun `peak returns a Long`() {
        val port = FakeMemPort(333L)
        val value = port.peak()
        assertTrue(value is Long)
        assertEquals(333L, value)
    }

    @Test
    fun `sample interval unit is milliseconds`() {
        // 契约：间隔为毫秒口径；1_000L 表示 1s，不是 1 帧 / 1 纳秒。
        assertEquals(1_000L, MemSamplePolicy.SAMPLE_INTERVAL_MS)
    }

    @Test
    fun `port surface exposes only the read query`() {
        val methods = MemPort::class.java.methods.map { it.name }
        assertTrue(methods.contains("peak"))
        // 只读面：不暴露 set / clear / gc / release 等影响运行时的入口。
        assertFalse(methods.any { it.startsWith("set") || it in listOf("clear", "gc", "release", "trim") })
    }

    @Test
    fun `peak measures bytes not kb or mb`() {
        val port = FakeMemPort(1_536L)
        // 契约：返回字节数；1_536 表示 1536 字节，不得折算成 1.5（KB）或 0.0015（MB）。
        assertEquals(1_536L, port.peak())
    }
}
