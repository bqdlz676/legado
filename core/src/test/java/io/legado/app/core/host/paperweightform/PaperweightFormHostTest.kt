package io.legado.app.core.host.paperweightform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 镇纸形制纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 覆盖正常、边界（0/1/极大/NaN）、非法入参、幂等、空态、等值归属、统计计数。
 */
class PaperweightFormHostTest {

    private fun host() = PaperweightFormHost()

    @Test
    fun `ready path computes volume weight pressure and rank`() {
        val h = host()
        // 底面积 1000 平方毫米、高 30 毫米、密度 2.6：体积 30 立方厘米，自重 78 克。
        val r = h.evaluate(1000.0, 30.0, 2.6)
        assertTrue(r.resolved)
        assertEquals(PaperweightFormReason.READY, r.reason)
        assertEquals(30.0, r.volumeCm3, 1e-9)
        assertEquals(78.0, r.weightG, 1e-9)
        assertEquals(765.18, r.pressurePa, 1e-9)
        assertEquals(5, r.windRank)
    }

    @Test
    fun `area zero returns area invalid`() {
        val r = host().evaluate(0.0, 30.0, 2.6)
        assertEquals(PaperweightFormReason.AREA_INVALID, r.reason)
        assertFalse(r.resolved)
    }

    @Test
    fun `area negative returns area invalid`() {
        val r = host().evaluate(-100.0, 30.0, 2.6)
        assertEquals(PaperweightFormReason.AREA_INVALID, r.reason)
    }

    @Test
    fun `area below minimum returns area invalid`() {
        val r = host().evaluate(199.9, 30.0, 2.6)
        assertEquals(PaperweightFormReason.AREA_INVALID, r.reason)
    }

    @Test
    fun `area above maximum returns area invalid`() {
        val r = host().evaluate(20000.1, 30.0, 2.6)
        assertEquals(PaperweightFormReason.AREA_INVALID, r.reason)
    }

    @Test
    fun `height zero returns height invalid`() {
        val r = host().evaluate(1000.0, 0.0, 2.6)
        assertEquals(PaperweightFormReason.HEIGHT_INVALID, r.reason)
    }

    @Test
    fun `height negative returns height invalid`() {
        val r = host().evaluate(1000.0, -4.0, 2.6)
        assertEquals(PaperweightFormReason.HEIGHT_INVALID, r.reason)
    }

    @Test
    fun `density zero returns density invalid`() {
        val r = host().evaluate(1000.0, 30.0, 0.0)
        assertEquals(PaperweightFormReason.DENSITY_INVALID, r.reason)
    }

    @Test
    fun `density above maximum returns density invalid`() {
        val r = host().evaluate(1000.0, 30.0, 3.21)
        assertEquals(PaperweightFormReason.DENSITY_INVALID, r.reason)
    }

    @Test
    fun `nan area returns nan input`() {
        val r = host().evaluate(Double.NaN, 30.0, 2.6)
        assertEquals(PaperweightFormReason.NAN_INPUT, r.reason)
    }

    @Test
    fun `all nan returns nan input`() {
        val r = host().evaluate(Double.NaN, Double.NaN, Double.NaN)
        assertEquals(PaperweightFormReason.NAN_INPUT, r.reason)
    }

    @Test
    fun `wind rank boundary values belong to higher rank`() {
        // 边界 5 / 15 / 30 / 60 帕按归高阶处理：恰值计入上一档。
        assertEquals(1, PaperweightFormModel.windRank(4.99))
        assertEquals(2, PaperweightFormModel.windRank(5.0))
        assertEquals(3, PaperweightFormModel.windRank(15.0))
        assertEquals(4, PaperweightFormModel.windRank(30.0))
        assertEquals(5, PaperweightFormModel.windRank(60.0))
    }

    @Test
    fun `pressure on zero area returns zero without divide by zero`() {
        assertEquals(0.0, PaperweightFormModel.pressurePa(78.0, 0.0), 1e-9)
    }

    @Test
    fun `repeated evaluate is idempotent and counts twice`() {
        val h = host()
        val first = h.evaluate(1000.0, 30.0, 2.6)
        val second = h.evaluate(1000.0, 30.0, 2.6)
        assertEquals(first, second)
        assertEquals(2, h.stats().eventTotal)
        assertEquals(2, h.stats().readyCount)
    }

    @Test
    fun `fresh host starts from empty state and zero stats`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(PaperweightFormStats.Empty, h.stats())
    }

    @Test
    fun `family band and stability are derived`() {
        val r = host().evaluate(1000.0, 30.0, 2.6)
        assertEquals(StoneFamily.MARBLE, r.family)
        assertFalse(r.stable)
    }

    @Test
    fun `stats split ready and invalid reasons`() {
        val h = host()
        h.evaluate(1000.0, 30.0, 2.6)
        h.evaluate(0.0, 30.0, 2.6)
        h.evaluate(1000.0, -1.0, 2.6)
        val s = h.stats()
        assertEquals(3, s.eventTotal)
        assertEquals(1, s.readyCount)
        assertEquals(2, s.invalidCount)
        assertEquals(1, s.areaInvalidCount)
        assertEquals(1, s.heightInvalidCount)
    }

    @Test
    fun `model derived helpers direct`() {
        assertEquals(30.0, PaperweightFormModel.volumeCm3(1000.0, 30.0), 1e-9)
        assertEquals(78.0, PaperweightFormModel.weightG(30.0, 2.6), 1e-9)
        assertEquals(1.0, PaperweightFormModel.marginToNextRank(4.0, 1), 1e-9)
        assertEquals(0.0, PaperweightFormModel.marginToNextRank(60.0, 5), 1e-9)

        assertEquals(StoneFamily.SANDSTONE, PaperweightFormModel.stoneFamily(1.9))
        assertEquals(StoneFamily.BLUESTONE, PaperweightFormModel.stoneFamily(2.3))
        assertEquals(StoneFamily.MARBLE, PaperweightFormModel.stoneFamily(2.7))
        assertEquals(StoneFamily.WHITE_STONE, PaperweightFormModel.stoneFamily(2.9))

        assertEquals(0.9487, PaperweightFormModel.slenderness(1000.0, 30.0), 1e-3)
        assertFalse(PaperweightFormModel.isStable(0.9487))
        assertTrue(PaperweightFormModel.isStable(0.2))
    }

    @Test
    fun `stats nan and density invalid counted`() {
        val h = host()
        h.evaluate(Double.NaN, 30.0, 2.6)
        h.evaluate(1000.0, 30.0, 0.0)
        val s = h.stats()
        assertEquals(2, s.eventTotal)
        assertEquals(1, s.nanCount)
        assertEquals(1, s.densityInvalidCount)
        assertEquals(2, s.invalidCount)
    }
}
