package io.legado.app.core.host.throwingstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 拉坯分阶单测。
 * 覆盖：五档正常落阶、四条边界归属（归较早工序）、NaN/零/负/极大/极微、幂等、空态汇总。
 */
class ThrowingStepHostTest {

    private val host = ThrowingStepHost()
    private val aggregator = ThrowingStepStatsAggregator()

    @Test
    fun `厚坯二十毫米落练泥档`() {
        val r = host.classify(20.0)
        assertEquals(ThrowingStage.CLAY_KNEAD.index, r.stageIndex)
    }

    @Test
    fun `十五毫米落拉坯档`() {
        val r = host.classify(15.0)
        assertEquals(ThrowingStage.WHEEL_THROW.index, r.stageIndex)
    }

    @Test
    fun `十毫米落修坯档`() {
        val r = host.classify(10.0)
        assertEquals(ThrowingStage.TRIM.index, r.stageIndex)
    }

    @Test
    fun `五毫米落上釉档`() {
        val r = host.classify(5.0)
        assertEquals(ThrowingStage.GLAZE_APPLY.index, r.stageIndex)
    }

    @Test
    fun `两毫米落入窑档`() {
        val r = host.classify(2.0)
        assertEquals(ThrowingStage.KILN_LOAD.index, r.stageIndex)
    }

    @Test
    fun `边界十八毫米归练泥（较早工序）`() {
        val r = host.classify(18.0)
        assertEquals(ThrowingStage.CLAY_KNEAD.index, r.stageIndex)
        assertTrue(r.boundaryHit)
    }

    @Test
    fun `边界十二毫米归拉坯（较早工序）`() {
        val r = host.classify(12.0)
        assertEquals(ThrowingStage.WHEEL_THROW.index, r.stageIndex)
        assertTrue(r.boundaryHit)
    }

    @Test
    fun `边界七毫米归修坯（较早工序）`() {
        val r = host.classify(7.0)
        assertEquals(ThrowingStage.TRIM.index, r.stageIndex)
        assertTrue(r.boundaryHit)
    }

    @Test
    fun `边界三点五毫米归上釉（较早工序）`() {
        val r = host.classify(3.5)
        assertEquals(ThrowingStage.GLAZE_APPLY.index, r.stageIndex)
        assertTrue(r.boundaryHit)
    }

    @Test
    fun `壁厚为 NaN 判非有限数`() {
        val r = host.classify(Double.NaN)
        assertEquals(ThrowingStepModel.CODE_NON_FINITE, r.errorCode)
        assertFalse(r.isValid)
    }

    @Test
    fun `壁厚为零判非正`() {
        val r = host.classify(0.0)
        assertEquals(ThrowingStepModel.CODE_NON_POSITIVE, r.errorCode)
    }

    @Test
    fun `壁厚为负判非正`() {
        val r = host.classify(-4.0)
        assertEquals(ThrowingStepModel.CODE_NON_POSITIVE, r.errorCode)
    }

    @Test
    fun `极大壁厚仍落练泥档不报错`() {
        val r = host.classify(99999.0)
        assertEquals(ThrowingStage.CLAY_KNEAD.index, r.stageIndex)
    }

    @Test
    fun `极微壁厚落入窑档不报错`() {
        val r = host.classify(0.1)
        assertEquals(ThrowingStage.KILN_LOAD.index, r.stageIndex)
    }

    @Test
    fun `同一壁厚重复判定结果一致（幂等）`() {
        assertEquals(host.classify(10.0), host.classify(10.0))
    }

    @Test
    fun `空批汇总返回空态对象`() {
        assertEquals(ThrowingStepStats.EMPTY, aggregator.summarize(emptyList()))
    }

    @Test
    fun `汇总按工序分档计数并单列边界件`() {
        val items = listOf(
            host.classify(20.0),
            host.classify(12.0),
            host.classify(10.0),
            host.classify(5.0),
            host.classify(2.0),
            host.classify(0.0)
        )
        val stats = aggregator.summarize(items)
        assertEquals(6, stats.total)
        assertEquals(1, stats.clayKneadCount)
        assertEquals(1, stats.wheelThrowCount)
        assertEquals(1, stats.trimCount)
        assertEquals(1, stats.glazeApplyCount)
        assertEquals(1, stats.kilnLoadCount)
        assertEquals(1, stats.boundaryHitCount)
        assertEquals(1, stats.errorCount)
    }

    @Test
    fun `按工序查询件数与分档一致`() {
        val items = listOf(host.classify(10.0), host.classify(9.0), host.classify(2.0))
        assertEquals(2, aggregator.countByStage(items, ThrowingStage.TRIM))
        assertEquals(1, aggregator.countByStage(items, ThrowingStage.KILN_LOAD))
    }
}
