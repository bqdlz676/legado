package io.legado.app.core.host.abrasivestep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 琢磨分阶 Host 测试（JUnit4）。
 * 覆盖五档正常落阶、四道边界等值归属、边界（0/NaN/负/极大）、幂等与空态汇总。
 */
class AbrasivestepHostTest {

    private val host = AbrasivestepHost()
    private val stats = AbrasivestepStats()

    @Test
    fun `粗料落入开料档`() {
        val r = host.classify(2000.0)
        assertTrue(r.ok)
        assertEquals(1, r.stageIndex)
        assertEquals("开料", r.stageLabel)
    }

    @Test
    fun `中粗料落入粗琢档`() {
        val r = host.classify(500.0)
        assertEquals(2, r.stageIndex)
        assertEquals("粗琢", r.stageLabel)
    }

    @Test
    fun `中细料落入细琢档`() {
        val r = host.classify(100.0)
        assertEquals(3, r.stageIndex)
        assertEquals("细琢", r.stageLabel)
    }

    @Test
    fun `细料落入抛光档`() {
        val r = host.classify(30.0)
        assertEquals(4, r.stageIndex)
        assertEquals("抛光", r.stageLabel)
    }

    @Test
    fun `极细料落入上蜡档`() {
        val r = host.classify(5.0)
        assertEquals(5, r.stageIndex)
        assertEquals("上蜡", r.stageLabel)
    }

    @Test
    fun `边界一千归开料粗档`() {
        val r = host.classify(AbrasivestepBoundaries.B1)
        assertEquals(1, r.stageIndex)
        assertEquals(AbrasivestepBoundaries.B1, r.hitBoundary, 1e-9)
    }

    @Test
    fun `边界二百五归粗琢档`() {
        val r = host.classify(AbrasivestepBoundaries.B2)
        assertEquals(2, r.stageIndex)
    }

    @Test
    fun `边界六十三归细琢档`() {
        val r = host.classify(AbrasivestepBoundaries.B3)
        assertEquals(3, r.stageIndex)
    }

    @Test
    fun `边界十归抛光档`() {
        val r = host.classify(AbrasivestepBoundaries.B4)
        assertEquals(4, r.stageIndex)
    }

    @Test
    fun `粒径为 NaN 返回 NaN 错误码`() {
        val r = host.classify(Double.NaN)
        assertTrue(!r.ok)
        assertEquals(AbrasivestepError.INPUT_NAN, r.errorCode)
    }

    @Test
    fun `负粒径返回负数错误码`() {
        val r = host.classify(-8.0)
        assertEquals(AbrasivestepError.NEGATIVE, r.errorCode)
    }

    @Test
    fun `超上限粒径返回越界错误码`() {
        val r = host.classify(AbrasivestepBoundaries.MAX_GRIT + 1.0)
        assertEquals(AbrasivestepError.OUT_OF_RANGE, r.errorCode)
    }

    @Test
    fun `零粒径兜底落入上蜡档`() {
        val r = host.classify(0.0)
        assertTrue(r.ok)
        assertEquals(5, r.stageIndex)
    }

    @Test
    fun `同一粒径两次落阶幂等`() {
        val a = host.classify(120.0)
        val b = host.classify(120.0)
        assertEquals(a.stageIndex, b.stageIndex)
        assertEquals(a.stageLabel, b.stageLabel)
    }

    @Test
    fun `汇总计数覆盖五档`() {
        val tally = host.tally(listOf(2000.0, 500.0, 100.0, 30.0, 5.0))
        assertEquals(1, tally[1])
        assertEquals(1, tally[2])
        assertEquals(1, tally[3])
        assertEquals(1, tally[4])
        assertEquals(1, tally[5])
    }

    @Test
    fun `空列表汇总返回全零结构`() {
        val s = stats.summarize(emptyList())
        assertEquals(0, s.total)
        assertEquals(0, s.okCount)
        assertEquals(0, stats.countOf(s, 1))
    }

    @Test
    fun `各档平均粒径按档分组`() {
        val results = listOf(host.classify(500.0), host.classify(300.0))
        val s = stats.summarize(results)
        assertEquals(2, s.okCount)
        assertEquals(400.0, s.perStageAvgGrit[2] ?: 0.0, 1e-9)
    }

    @Test
    fun `档序枚举可按序号取回`() {
        assertEquals(Abrasivestage.FINE_GRIND, Abrasivestage.byIndex(3))
        assertTrue(Abrasivestage.byIndex(99) == null)
    }
}
