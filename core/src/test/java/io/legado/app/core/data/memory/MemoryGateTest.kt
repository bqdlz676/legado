package io.legado.app.core.data.memory

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [MemoryGate] 内存峰值三档裁决纯函数单测（纯 JVM）。
 *
 * 断言回源切片-21 §1.7：≤100MB 过；100–120MB 待优化并挂账优化项；>120MB 打回；
 * 边界值 100.0 归过、120.0 归待优化；旧 180MB 口径不在本件出现。
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class MemoryGateTest {

    @Test
    fun `一百 MB 及以下判过`() {
        // 红点：分界放宽到 120 才过，或 100 整误落待优化档。
        assertTrue(MemoryGate.judge(90.0).tier == MemoryTier.PASS)
        assertEquals(MemoryTier.PASS, MemoryGate.judge(100.0).tier)
        assertTrue(MemoryGate.judge(100.0).allowed)
    }

    @Test
    fun `一百到一百二十 MB 判待优化并带回优化项`() {
        // 红点：中档丢优化项挂账，或 120.0 整误落打回档。
        val verdict = MemoryGate.judge(
            peakPssMb = 110.0,
            optimizationItems = listOf("OPT-1 地图纹理降采样", "OPT-2 地名索引退按需"),
        )
        assertEquals(MemoryTier.OPTIMIZE, verdict.tier)
        assertTrue(verdict.allowed)
        assertEquals(2, verdict.optimizationItems.size)
        assertTrue(verdict.reason.contains("待优化"))

        val edge = MemoryGate.judge(120.0)
        assertEquals(MemoryTier.OPTIMIZE, edge.tier)
    }

    @Test
    fun `超过一百二十 MB 打回且不带优化项`() {
        // 红点：高档仍放行或错带中档优化项，门禁被绕过。
        val verdict = MemoryGate.judge(120.1, optimizationItems = listOf("不应带回"))
        assertEquals(MemoryTier.REJECT, verdict.tier)
        assertFalse(verdict.allowed)
        assertTrue(verdict.optimizationItems.isEmpty())
        assertTrue(verdict.reason.contains("打回"))

        val high = MemoryGate.judge(130.0)
        assertEquals(MemoryTier.REJECT, high.tier)
    }

    @Test
    fun `中档空挂优化项时文案标注缺失`() {
        // 红点：空挂被当成正常中档放行，报告看不到「优化项缺失」信号。
        val verdict = MemoryGate.judge(115.0)
        assertEquals(MemoryTier.OPTIMIZE, verdict.tier)
        assertTrue(verdict.optimizationItems.isEmpty())
        assertTrue(verdict.reason.contains("优化项缺失"))
    }

    @Test
    fun `负峰值读数钳零按过档处理`() {
        // 红点：负值穿透成异常，或误判打回。
        val verdict = MemoryGate.judge(-5.0)
        assertEquals(0.0, verdict.peakPssMb, 0.0001)
        assertEquals(MemoryTier.PASS, verdict.tier)
    }

    @Test
    fun `阈值线与规格三档一致`() {
        // 红点：阈值常量被改成旧 180MB 红线或其它数值，bench 口径漂移。
        assertEquals(100.0, MemoryGate.PASS_LIMIT_MB, 0.0001)
        assertEquals(120.0, MemoryGate.REJECT_LIMIT_MB, 0.0001)
    }
}
