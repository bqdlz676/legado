package io.legado.app.core.host.soakgrindstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * SoakgrindHostTest —— 分阶包验收。
 * 覆盖：五阶正常落阶、四条边界归属（归高阶）、NaN/负温非法、幂等、空态、统计口径。
 */
class SoakgrindHostTest {

    private val host = SoakgrindHost()
    private val stats = SoakgrindStats()

    @Test
    fun `四十度以下落磨浆`() {
        val r = host.classify(20.0)
        assertEquals(SoakgrindStage.GRIND, r.stageCode)
    }

    @Test
    fun `边界四十归高阶滤渣`() {
        val r = host.classify(SoakgrindBounds.B1)
        assertEquals(SoakgrindStage.STRAIN, r.stageCode)
        assertTrue(r.atBoundary)
    }

    @Test
    fun `六十以下落滤渣`() {
        val r = host.classify(59.9)
        assertEquals(SoakgrindStage.STRAIN, r.stageCode)
    }

    @Test
    fun `边界六十归高阶煮浆`() {
        val r = host.classify(SoakgrindBounds.B2)
        assertEquals(SoakgrindStage.BOIL, r.stageCode)
        assertTrue(r.atBoundary)
    }

    @Test
    fun `八十五以下落煮浆`() {
        val r = host.classify(84.0)
        assertEquals(SoakgrindStage.BOIL, r.stageCode)
    }

    @Test
    fun `边界八十五归高阶点浆`() {
        val r = host.classify(SoakgrindBounds.B3)
        assertEquals(SoakgrindStage.CURD, r.stageCode)
        assertTrue(r.atBoundary)
    }

    @Test
    fun `九十八以下落点浆`() {
        val r = host.classify(97.0)
        assertEquals(SoakgrindStage.CURD, r.stageCode)
    }

    @Test
    fun `边界九十八归高阶蹲脑`() {
        val r = host.classify(SoakgrindBounds.B4)
        assertEquals(SoakgrindStage.REST, r.stageCode)
        assertTrue(r.atBoundary)
    }

    @Test
    fun `九十八以上落蹲脑`() {
        val r = host.classify(100.0)
        assertEquals(SoakgrindStage.REST, r.stageCode)
    }

    @Test
    fun `温度为NaN判非法`() {
        val r = host.classify(Double.NaN)
        assertFalse(r.isValid)
        assertEquals(SoakgrindCode.TEMP_NAN, r.errorCode)
    }

    @Test
    fun `温度为负判非法`() {
        val r = host.classify(-5.0)
        assertFalse(r.isValid)
        assertEquals(SoakgrindCode.TEMP_NEG, r.errorCode)
    }

    @Test
    fun `非边界温度边界标记为假`() {
        assertFalse(host.isBoundary(41.0))
        assertFalse(host.isBoundary(84.9))
    }

    @Test
    fun `复核与首判一致幂等`() {
        val first = host.classify(77.0)
        val second = host.recheck(77.0)
        assertEquals(first.stageCode, second.stageCode)
        assertEquals(first.atBoundary, second.atBoundary)
    }

    @Test
    fun `空批不算全部落阶`() {
        assertFalse(stats.allClassified(emptyList()))
    }

    @Test
    fun `干净批次全部落阶为真`() {
        val list = listOf(host.classify(20.0), host.classify(70.0), host.classify(90.0))
        assertTrue(stats.allClassified(list))
    }

    @Test
    fun `各阶计数与占比正确`() {
        val list = listOf(
            host.classify(20.0),
            host.classify(50.0),
            host.classify(50.0),
            host.classify(70.0),
        )
        val summary = stats.summarize(list)
        assertEquals(4, summary.validCount)
        assertEquals(1, stats.countOf(list, SoakgrindStage.GRIND))
        assertEquals(2, stats.countOf(list, SoakgrindStage.STRAIN))
        assertEquals(1, stats.countOf(list, SoakgrindStage.BOIL))
    }

    @Test
    fun `主导阶取条数最多者`() {
        val list = listOf(
            host.classify(50.0),
            host.classify(55.0),
            host.classify(70.0),
        )
        val summary = stats.summarize(list)
        assertEquals(SoakgrindStage.STRAIN, summary.dominantStage)
    }

    @Test
    fun `边界命中计数正确`() {
        val list = listOf(
            host.classify(40.0),
            host.classify(50.0),
            host.classify(85.0),
        )
        assertEquals(2, stats.boundaryCount(list))
    }

    @Test
    fun `非法记录不进温区桶`() {
        val list = listOf(host.classify(Double.NaN), host.classify(-1.0), host.classify(30.0))
        val summary = stats.summarize(list)
        assertEquals(2, summary.invalidCount)
        assertEquals(1, summary.validCount)
    }

    @Test
    fun `零温落磨浆`() {
        assertEquals(SoakgrindStage.GRIND, host.classify(0.0).stageCode)
    }

    @Test
    fun `极巨温落蹲脑不抛异常`() {
        val r = host.classify(10_000.0)
        assertTrue(r.isValid)
        assertEquals(SoakgrindStage.REST, r.stageCode)
    }

    @Test
    fun `未知阶段编号兜底中文名`() {
        assertEquals("未定阶", SoakgrindName.of(-99))
    }

    @Test
    fun `窗口内温度判在窗`() {
        assertTrue(host.inWindow(SoakgrindStage.BOIL, 70.0))
        assertFalse(host.inWindow(SoakgrindStage.BOIL, 30.0))
    }

    @Test
    fun `相邻工序判定`() {
        assertTrue(host.isAdjacent(SoakgrindStage.GRIND, SoakgrindStage.STRAIN))
        assertFalse(host.isAdjacent(SoakgrindStage.GRIND, SoakgrindStage.BOIL))
    }

    @Test
    fun `五阶全覆盖判定`() {
        val list = SoakgrindOrder.sequence().map { host.classify(SoakgrindWindow.of(it).first) }
        assertTrue(stats.coversAllStages(list))
    }

    @Test
    fun `温区一览含五阶`() {
        assertEquals(5, host.stageWindowTable().size)
    }
}
