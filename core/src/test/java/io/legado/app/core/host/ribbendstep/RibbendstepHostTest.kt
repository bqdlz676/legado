package io.legado.app.core.host.ribbendstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ribbendstep 分阶测试：覆盖五阶落位、四档边界等值归属、
 * 非有限数、非正料、超上限、幂等与汇总计数。
 */
class RibbendstepHostTest {

    private val host = RibbendstepHost()

    @Test
    fun `厚毛坯落在削骨阶`() {
        val r = host.classifyThickness(4.0)
        assertTrue(r.ok)
        assertEquals(1, r.stepIndex)
        assertEquals("削骨", r.stepName)
    }

    @Test
    fun `中等厚度落在打磨阶`() {
        val r = host.classifyThickness(2.7)
        assertEquals(2, r.stepIndex)
        assertEquals("打磨", r.stepName)
    }

    @Test
    fun `偏薄骨料落在烫钉阶`() {
        val r = host.classifyThickness(1.8)
        assertEquals(3, r.stepIndex)
        assertEquals("烫钉", r.stepName)
    }

    @Test
    fun `近薄骨料落在穿面阶`() {
        val r = host.classifyThickness(1.1)
        assertEquals(4, r.stepIndex)
        assertEquals("穿面", r.stepName)
    }

    @Test
    fun `极薄骨料落在收边阶`() {
        val r = host.classifyThickness(0.5)
        assertEquals(5, r.stepIndex)
        assertEquals("收边", r.stepName)
    }

    @Test
    fun `边界三点二归高阶打磨`() {
        val r = host.classifyThickness(RIBB_BOUNDARY_1)
        assertEquals(2, r.stepIndex)
        assertTrue(r.boundaryHit)
    }

    @Test
    fun `边界二点二归高阶烫钉`() {
        val r = host.classifyThickness(RIBB_BOUNDARY_2)
        assertEquals(3, r.stepIndex)
        assertTrue(r.boundaryHit)
    }

    @Test
    fun `边界一点四归高阶穿面`() {
        val r = host.classifyThickness(RIBB_BOUNDARY_3)
        assertEquals(4, r.stepIndex)
        assertTrue(r.boundaryHit)
    }

    @Test
    fun `边界零点八归高阶收边`() {
        val r = host.classifyThickness(RIBB_BOUNDARY_4)
        assertEquals(5, r.stepIndex)
        assertTrue(r.boundaryHit)
    }

    @Test
    fun `非边界料不标记临界`() {
        val r = host.classifyThickness(2.7)
        assertFalse(r.boundaryHit)
    }

    @Test
    fun `厚度 NaN 判非有限数`() {
        val r = host.classifyThickness(Double.NaN)
        assertEquals(RIBB_ERR_NON_FINITE, r.errorCode)
        assertFalse(r.ok)
    }

    @Test
    fun `厚度无穷大判非有限数`() {
        val r = host.classifyThickness(Double.POSITIVE_INFINITY)
        assertEquals(RIBB_ERR_NON_FINITE, r.errorCode)
    }

    @Test
    fun `零厚度判非正`() {
        val r = host.classifyThickness(0.0)
        assertEquals(RIBB_ERR_NON_POSITIVE, r.errorCode)
    }

    @Test
    fun `负厚度判非正`() {
        val r = host.classifyThickness(-1.5)
        assertEquals(RIBB_ERR_NON_POSITIVE, r.errorCode)
    }

    @Test
    fun `超上限厚度判毛坯越界`() {
        val r = host.classifyThickness(12.0)
        assertEquals(RIBB_ERR_OVERSIZE, r.errorCode)
    }

    @Test
    fun `非法结果阶号回零阶名为空`() {
        val r = host.classifyThickness(-2.0)
        assertEquals(0, r.stepIndex)
        assertEquals("", r.stepName)
    }

    @Test
    fun `同一厚度两次落阶一致幂等`() {
        val first = host.classifyThickness(1.8)
        val second = host.classifyThickness(1.8)
        assertEquals(first.stepIndex, second.stepIndex)
        assertEquals(first.bandLabel, second.bandLabel)
    }

    @Test
    fun `批量落阶顺序与入参一致`() {
        val list = listOf(4.0, 0.5, -1.0, 2.2)
        val results = host.classifyAll(list)
        assertEquals(4, results.size)
        assertEquals(1, results[0].stepIndex)
        assertEquals(5, results[1].stepIndex)
        assertEquals(RIBB_ERR_NON_POSITIVE, results[2].errorCode)
        assertEquals(3, results[3].stepIndex)
    }

    @Test
    fun `削骨阶距下一边界为余量差`() {
        val remain = host.distanceToNextBoundary(4.0)
        assertEquals(4.0 - RIBB_BOUNDARY_1, remain, 1e-9)
    }

    @Test
    fun `空台账汇总回零值不抛异常`() {
        val report = RibbendstepStats().summarize(emptyList())
        assertEquals(0, report.total)
        assertEquals(0, report.validCount)
        assertEquals(0.0, report.validAverageThickness, 1e-9)
        assertEquals(0, report.boundaryHitCount)
    }

    @Test
    fun `汇总按阶计数并统计临界料`() {
        val results = host.classifyAll(listOf(4.0, 2.7, 2.7, RIBB_BOUNDARY_1, -1.0))
        val report = RibbendstepStats().summarize(results)
        assertEquals(5, report.total)
        assertEquals(4, report.validCount)
        assertEquals(1, report.invalidCount)
        // 阶2 区间 (2.2, 3.2]：两条 2.7 加上边界值 3.2（边界归薄侧高阶）共 3 条。
        assertEquals(3, report.stageTally[2])
        assertEquals(1, report.boundaryHitCount)
    }

    @Test
    fun `按阶拉取清单只含该阶有效料`() {
        val results = host.classifyAll(listOf(4.0, 1.8, 1.1))
        val stage3 = RibbendstepStats().listByStage(results, 3)
        assertEquals(1, stage3.size)
        assertEquals(1.8, stage3[0].thicknessMm, 1e-9)
    }
}
