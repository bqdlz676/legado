package io.legado.app.core.data.memory

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [MemoryGate] 内存峰值红线裁决纯函数单测（纯 JVM）。
 *
 * 断言回源总规格 §4.1：峰值 PSS ≤180MB 过；>180MB 打回；边界值 180.0 整归过档。
 * 旧 100/120MB 三档口径不在本件出现。每条用例标注「改坏哪条生产规则会让它红」。
 */
class MemoryGateTest {

    @Test
    fun `一百八十 MB 及以下判过`() {
        // 红点：分界放宽到 200+ 才过，或 180.0 整误落打回档。
        assertTrue(MemoryGate.judge(170.0).tier == MemoryTier.PASS)
        assertEquals(MemoryTier.PASS, MemoryGate.judge(180.0).tier)
        assertTrue(MemoryGate.judge(180.0).allowed)
    }

    @Test
    fun `超过一百八十 MB 打回且不放行`() {
        // 红点：高档仍放行，或红线被放宽到其它数值。
        val verdict = MemoryGate.judge(180.1)
        assertEquals(MemoryTier.REJECT, verdict.tier)
        assertFalse(verdict.allowed)
        assertTrue(verdict.reason.contains("打回"))

        val high = MemoryGate.judge(195.0)
        assertEquals(MemoryTier.REJECT, high.tier)
    }

    @Test
    fun `负峰值读数钳零按过档处理`() {
        // 红点：负值穿透成异常，或误判打回。
        val verdict = MemoryGate.judge(-5.0)
        assertEquals(0.0, verdict.peakPssMb, 0.0001)
        assertEquals(MemoryTier.PASS, verdict.tier)
    }

    @Test
    fun `阈值线与规格红线一致`() {
        // 红点：阈值常量被改回旧 100/120MB 三档或其它数值，bench 口径漂移。
        assertEquals(180.0, MemoryGate.PASS_LIMIT_MB, 0.0001)
    }
}
