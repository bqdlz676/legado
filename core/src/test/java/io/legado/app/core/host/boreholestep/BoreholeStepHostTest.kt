package io.legado.app.core.host.boreholestep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 开孔分阶包测试：覆盖四档落档、边界值归属、阶段判定、非法入参与幂等。
 * 边界归属写死：0.30 归良、0.60 归可修、1.00 归需重钻。
 */
class BoreholeStepHostTest {

    private val host = BoreholeStepHost()

    @Test
    fun `良档内偏差判良且通过`() {
        val r = host.advance(3, 0.12)
        assertEquals(BoreholeStepBand.GOOD, r.band)
        assertTrue(r.passed)
    }

    @Test
    fun `边界值零点三零归入良档`() {
        val (band, onBoundary) = host.classify(0.30)
        assertEquals(BoreholeStepBand.GOOD, band)
        assertTrue(onBoundary)
    }

    @Test
    fun `刚过零点三一归入可修档`() {
        val band = host.classify(0.31).first
        assertEquals(BoreholeStepBand.REPAIRABLE, band)
    }

    @Test
    fun `边界值零点六零归入可修档`() {
        val (band, onBoundary) = host.classify(0.60)
        assertEquals(BoreholeStepBand.REPAIRABLE, band)
        assertTrue(onBoundary)
    }

    @Test
    fun `刚过零点六一归入需重钻档`() {
        val band = host.classify(0.61).first
        assertEquals(BoreholeStepBand.REDRILL, band)
    }

    @Test
    fun `边界值一点零零归入需重钻档`() {
        val (band, onBoundary) = host.classify(1.00)
        assertEquals(BoreholeStepBand.REDRILL, band)
        assertTrue(onBoundary)
    }

    @Test
    fun `超过一点零一归入作废档`() {
        val band = host.classify(1.01).first
        assertEquals(BoreholeStepBand.REJECT, band)
    }

    @Test
    fun `负偏差按绝对值落档`() {
        val r = host.advance(3, -0.20)
        assertEquals(BoreholeStepBand.GOOD, r.band)
    }

    @Test
    fun `五个阶段名称齐全且顺序固定`() {
        val names = host.stageNames()
        assertEquals(5, names.size)
        assertEquals("选竹", names[0])
        assertEquals("校直", names[1])
        assertEquals("挖吹口", names[2])
        assertEquals("开音孔", names[3])
        assertEquals("修内膛", names[4])
    }

    @Test
    fun `未知阶段索引落成非法阶且不通过`() {
        val r = host.advance(9, 0.1)
        assertEquals("未知阶", r.stageName)
        assertFalse(r.passed)
    }

    @Test
    fun `良档结果可过阶作废档不可过阶`() {
        assertTrue(host.advance(0, 0.05).passed)
        assertFalse(host.advance(3, 1.40).passed)
    }

    @Test
    fun `重复判定同一偏差结果幂等一致`() {
        val a = host.advance(2, 0.44)
        val b = host.advance(2, 0.44)
        assertEquals(a.band, b.band)
        assertEquals(a.passed, b.passed)
        assertEquals(a.onBoundary, b.onBoundary)
    }

    @Test
    fun `零偏差归良档并通过`() {
        val r = host.advance(4, 0.0)
        assertEquals(BoreholeStepBand.GOOD, r.band)
        assertTrue(r.passed)
    }

    @Test
    fun `NaN 偏差兜底进作废档且不抛异常`() {
        val r = host.advance(3, Double.NaN)
        assertEquals(BoreholeStepBand.REJECT, r.band)
        assertFalse(r.passed)
    }

    @Test
    fun `边界标志只在三条边界值上置真`() {
        assertTrue(host.classify(0.30).second)
        assertTrue(host.classify(-0.60).second)
        assertTrue(host.classify(1.00).second)
        assertFalse(host.classify(0.15).second)
    }

    @Test
    fun `空批次汇总返回全零安全对象`() {
        val summary = BoreholeStepStats().summarize(emptyList())
        assertEquals(0, summary.total)
        assertEquals(0.0, summary.passRate, 1e-9)
        assertEquals(0, summary.boundaryCount)
    }
}
