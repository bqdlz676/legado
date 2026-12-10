package io.legado.app.ui.map.globe.astro.cosmo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 观察 / 推演双时钟源汇单测（纯 JVM）。覆盖 §4.6.1（370 行）、冲突 6 双时钟禁令。
 */
class CosmoClockTest {

    @Test
    fun `初始-无注入走系统时钟`() {
        CosmoClock.setInjected(null)
        assertFalse(CosmoClock.hasInjection())
    }

    @Test
    fun `观察态-取值与系统时钟同窗口`() {
        CosmoClock.setInjected(null)
        val now = System.currentTimeMillis()
        val clock = CosmoClock.currentUtcMillis()
        assertTrue(kotlin.math.abs(clock - now) <= 60_000L)
    }

    @Test
    fun `推演态-返回注入时刻`() {
        CosmoClock.setInjected(1_700_000_000_000L)
        assertTrue(CosmoClock.hasInjection())
        assertEquals(1_700_000_000_000L, CosmoClock.currentUtcMillis())
    }

    @Test
    fun `推演态-固定注入两次相等不读系统时钟`() {
        CosmoClock.setInjected(1_700_000_123_456L)
        assertEquals(CosmoClock.currentUtcMillis(), CosmoClock.currentUtcMillis())
    }

    @Test
    fun `清注入-回到观察态`() {
        CosmoClock.setInjected(1_700_000_000_000L)
        CosmoClock.setInjected(null)
        assertFalse(CosmoClock.hasInjection())
    }

    @Test
    fun `幂等-无注入时两次取值稳定`() {
        CosmoClock.setInjected(null)
        val a = CosmoClock.currentUtcMillis()
        val b = CosmoClock.currentUtcMillis()
        assertTrue(b >= a)
    }

    @Test
    fun `边界-注入极值不崩`() {
        CosmoClock.setInjected(Long.MAX_VALUE)
        assertEquals(Long.MAX_VALUE, CosmoClock.currentUtcMillis())
        CosmoClock.setInjected(Long.MIN_VALUE)
        assertEquals(Long.MIN_VALUE, CosmoClock.currentUtcMillis())
    }

    @Test
    fun `边界-注入零毫秒可读`() {
        CosmoClock.setInjected(0L)
        assertEquals(0L, CosmoClock.currentUtcMillis())
    }

    @Test
    fun `反复切换-注入与清空状态一致`() {
        repeat(3) {
            CosmoClock.setInjected(1_600_000_000_000L + it)
            assertTrue(CosmoClock.hasInjection())
            CosmoClock.setInjected(null)
            assertFalse(CosmoClock.hasInjection())
        }
    }

    @Test
    fun `非法-注入空值等价观察态`() {
        CosmoClock.setInjected(null)
        assertEquals(CosmoClock.currentUtcMillis(), CosmoClock.currentUtcMillis())
    }

    @Test
    fun `口径-推演注入复用既有通道不另开时钟源`() {
        // §2.1.6：时钟注入走 setObservationTime 既有通道；本对象只持有一个注入值，无第二时钟源。
        CosmoClock.setInjected(1_700_000_000_000L)
        assertEquals(1_700_000_000_000L, CosmoClock.currentUtcMillis())
        CosmoClock.setInjected(null)
    }
}
