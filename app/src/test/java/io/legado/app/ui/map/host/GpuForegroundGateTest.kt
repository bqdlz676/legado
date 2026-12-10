package io.legado.app.ui.map.host

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-503 [GpuForegroundGate] 单测：单持有互斥、双持有拒绝、抢占降级静态帧、release 幂等。
 */
class GpuForegroundGateTest {

    @Test
    fun `空闲门 acquire 成功`() {
        val gate = GpuForegroundGate()
        assertTrue(gate.acquire("map-page"))
        assertTrue(gate.isHeld())
    }

    @Test
    fun `持有者记录为申请 owner`() {
        val gate = GpuForegroundGate()
        gate.acquire("reader-page")
        assertEquals("reader-page", gate.currentHolder())
    }

    @Test
    fun `第二个不同 owner 双持有拒绝`() {
        val gate = GpuForegroundGate()
        gate.acquire("reader-page")
        assertFalse(gate.acquire("map-page"))
    }

    @Test
    fun `双持有拒绝后原持有者不变`() {
        val gate = GpuForegroundGate()
        gate.acquire("reader-page")
        gate.acquire("map-page")
        assertEquals("reader-page", gate.currentHolder())
    }

    @Test
    fun `同一 owner 重复 acquire 返回 true 重入`() {
        val gate = GpuForegroundGate()
        gate.acquire("reader-page")
        assertTrue(gate.acquire("reader-page"))
        assertEquals("reader-page", gate.currentHolder())
    }

    @Test
    fun `release 后门回到空闲`() {
        val gate = GpuForegroundGate()
        gate.acquire("reader-page")
        gate.release("reader-page")
        assertFalse(gate.isHeld())
        assertNull(gate.currentHolder())
    }

    @Test
    fun `release 幂等 二次释放不抛异常 持有者仍为空`() {
        val gate = GpuForegroundGate()
        gate.acquire("reader-page")
        gate.release("reader-page")
        gate.release("reader-page")
        assertFalse(gate.isHeld())
        assertNull(gate.currentHolder())
        assertEquals(2, gate.releaseCallCount)
    }

    @Test
    fun `release 非持有者为 no-op 不抛异常`() {
        val gate = GpuForegroundGate()
        gate.acquire("reader-page")
        gate.release("map-page")
        assertEquals("reader-page", gate.currentHolder())
    }

    @Test
    fun `空门 release 为 no-op 不抛异常`() {
        val gate = GpuForegroundGate()
        gate.release("reader-page")
        assertFalse(gate.isHeld())
    }

    @Test
    fun `preempt 抢占成功 原持有者被挤下`() {
        val gate = GpuForegroundGate()
        gate.acquire("reader-page")
        assertTrue(gate.acquire("map-page", preempt = true))
        assertEquals("map-page", gate.currentHolder())
    }

    @Test
    fun `被抢占方登记降级静态帧且不抛异常`() {
        val gate = GpuForegroundGate()
        gate.acquire("reader-page")
        gate.acquire("map-page", preempt = true)
        assertTrue(gate.isDegraded("reader-page"))
        assertFalse(gate.isDegraded("map-page"))
    }

    @Test
    fun `抢占回调被调用 参数为被抢占方`() {
        val seen = mutableListOf<String>()
        val gate = GpuForegroundGate()
        gate.registerPreemptCallback { seen += it }
        gate.acquire("reader-page")
        gate.acquire("map-page", preempt = true)
        assertEquals(listOf("reader-page"), seen)
    }

    @Test
    fun `阅读页持有期间地图页拒绝 释放后地图页可持有`() {
        val gate = GpuForegroundGate()
        assertTrue(gate.acquire("reader-page"))
        assertFalse(gate.acquire("map-page"))
        gate.release("reader-page")
        assertTrue(gate.acquire("map-page"))
        assertEquals("map-page", gate.currentHolder())
    }

    @Test
    fun `被抢占方重新 acquire 后降级标记清除`() {
        val gate = GpuForegroundGate()
        gate.acquire("reader-page")
        gate.acquire("map-page", preempt = true)
        gate.release("map-page")
        assertTrue(gate.acquire("reader-page"))
        assertFalse(gate.isDegraded("reader-page"))
    }

    @Test
    fun `降级集合返回快照 不影响内部集合`() {
        val gate = GpuForegroundGate()
        gate.acquire("reader-page")
        gate.acquire("map-page", preempt = true)
        val snapshot = gate.degradedOwners()
        assertEquals(setOf("reader-page"), snapshot)
        gate.release("map-page")
        gate.acquire("reader-page")
        assertFalse(gate.degradedOwners().contains("reader-page"))
    }
}
