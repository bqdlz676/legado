package io.legado.app.core.host.abrasivestep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    @Test
    fun `stage neighbors move up and down with null ends`() {
        assertEquals(Abrasivestage.COARSE_GRIND, host.nextStage(1))
        assertEquals(Abrasivestage.ROUGH_CUT, host.previousStage(2))
        assertTrue(host.nextStage(5) == null)
        assertTrue(host.previousStage(1) == null)
    }

    @Test
    fun `coarser comparison guards dirty grit`() {
        assertTrue(host.isCoarser(500.0, 300.0))
        assertFalse(host.isCoarser(300.0, 500.0))
        assertFalse(host.isCoarser(Double.NaN, 1.0))
        assertFalse(host.isCoarser(-1.0, 1.0))
        assertFalse(host.isCoarser(Double.POSITIVE_INFINITY, 1.0))
        assertFalse(host.isCoarser(1.0, Double.POSITIVE_INFINITY))
    }

    @Test
    fun `labels range and purpose resolve by index`() {
        assertEquals("63–250 µm", host.rangeText(3))
        assertEquals("开料", host.stageLabel(1))
        assertEquals("封护表面，补足温润光泽", host.purposeOf(5))
        assertEquals("", host.rangeText(99))
        assertEquals("", host.stageLabel(99))
        assertEquals("", host.purposeOf(99))
    }

    @Test
    fun `boundary list index and nearest boundary settle on fixed values`() {
        assertEquals(listOf(1000.0, 250.0, 63.0, 10.0), host.boundaryList())
        assertEquals(4, host.boundaryCount())
        assertEquals(5, host.stageTotal())
        assertEquals("µm", host.gritUnit())
        assertEquals(2, host.boundaryIndex(250.0))
        assertEquals(0, host.boundaryIndex(12.0))
        assertEquals(0, host.boundaryIndex(Double.NaN))
        assertEquals(250.0, host.nearestBoundary(250.0), 1e-9)
        assertEquals(10.0, host.nearestBoundary(12.0), 1e-9)
        assertEquals(0.0, host.nearestBoundary(Double.NaN), 1e-9)
    }

    @Test
    fun `progression and coarse-to-fine follow stage order`() {
        assertEquals(listOf(1, 5), host.progression(listOf(2000.0, 5.0)))
        assertTrue(host.isCoarseToFine(listOf(2000.0, 500.0, 100.0, 30.0, 5.0)))
        assertFalse(host.isCoarseToFine(listOf(5.0, 2000.0)))
    }

    @Test
    fun `describe renders stage range or error message`() {
        assertEquals("粗琢（250–1000 µm）", host.describe(host.classify(500.0)))
        assertEquals("粒径为 NaN", host.describe(host.classify(Double.NaN)))
    }

    @Test
    fun `first and last stage flags`() {
        assertTrue(host.isFirstStage(1))
        assertTrue(host.isLastStage(5))
        assertFalse(host.isFirstStage(2))
        assertFalse(host.isLastStage(4))
    }

    @Test
    fun `stats aggregate counts range and ratios`() {
        val results = host.classifyAll(listOf(2000.0, 500.0, 100.0, 30.0, 5.0, Double.NaN))
        val summary = stats.summarize(results)
        assertEquals(5, stats.validCount(results))
        assertEquals(1, stats.errorCount(results))
        assertEquals(5, stats.coveredStages(summary))
        assertTrue(stats.allStagesCovered(summary))
        assertEquals(listOf("开料", "粗琢", "细琢", "抛光", "上蜡"), stats.coveredStageLabels(summary))
        assertEquals(527.0, stats.averageGrit(results), 1e-9)
        assertEquals(2000.0, stats.coarsestGrit(results), 1e-9)
        assertEquals(5.0, stats.finestGrit(results), 1e-9)
        assertEquals(5.0 to 2000.0, stats.gritRange(results))
        assertEquals(2635.0, stats.totalGrit(results), 1e-9)
        assertEquals(0.2, stats.stageRatios(summary)[2] ?: -1.0, 1e-9)
        assertEquals(listOf("粒径为 NaN"), stats.errorMessages(results))
        assertEquals(5, stats.stageCount())
        assertEquals(500.0, stats.maxGritByStage(results)[2] ?: -1.0, 1e-9)
        assertEquals(500.0, stats.minGritByStage(results)[2] ?: -1.0, 1e-9)
        assertTrue(stats.maxGritByStage(emptyList()).isEmpty())
    }

    @Test
    fun `stage purpose list carries label and purpose for all five stages`() {
        assertEquals(
            listOf(
                "开料：锯切分割坯料，去大块余料",
                "粗琢：打荒定形，琢出器形轮廓",
                "细琢：修顺线条，细化表面起伏",
                "抛光：磨去细痕，提亮表面光泽",
                "上蜡：封护表面，补足温润光泽"
            ),
            host.stagePurposeList()
        )
    }

    @Test
    fun `stats coarse-to-fine delegates to host order check`() {
        assertTrue(stats.isCoarseToFine(host.classifyAll(listOf(2000.0, 500.0, 5.0))))
        assertFalse(stats.isCoarseToFine(host.classifyAll(listOf(5.0, 2000.0))))
    }
}
