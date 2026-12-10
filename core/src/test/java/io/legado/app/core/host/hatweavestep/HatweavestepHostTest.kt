package io.legado.app.core.host.hatweavestep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 分阶模块单测：五档正常落阶、四道边界等值归属、非法入参、空态汇总与幂等。
 * 边界口径：等于边界值归高阶（细档），断言按此写死。
 */
class HatweavestepHostTest {

    private val host = HatweavestepHost()
    private val stats = HatweavestepStats()

    @Test
    fun `宽篾落入劈篾阶`() {
        val r = host.classify(StepInput(10.0))
        assertTrue(r.ok)
        assertEquals(1, r.stageIndex)
        assertEquals(StepStage.SPLIT.label, r.stageLabel)
    }

    @Test
    fun `中宽篾落入编骨架阶`() {
        val r = host.classify(StepInput(6.0))
        assertTrue(r.ok)
        assertEquals(2, r.stageIndex)
    }

    @Test
    fun `夹叶档篾宽落入夹叶阶`() {
        val r = host.classify(StepInput(4.0))
        assertTrue(r.ok)
        assertEquals(3, r.stageIndex)
    }

    @Test
    fun `缝边档篾宽落入缝边阶`() {
        val r = host.classify(StepInput(2.0))
        assertTrue(r.ok)
        assertEquals(4, r.stageIndex)
    }

    @Test
    fun `细篾落入上油阶`() {
        val r = host.classify(StepInput(1.0))
        assertTrue(r.ok)
        assertEquals(5, r.stageIndex)
    }

    @Test
    fun `边界8点0归高阶编骨架`() {
        val r = host.classify(StepInput(StepLimits.B1))
        assertTrue(r.ok)
        assertEquals(2, r.stageIndex)
        assertTrue(r.boundaryHit)
    }

    @Test
    fun `边界5点0归高阶夹叶`() {
        val r = host.classify(StepInput(StepLimits.B2))
        assertEquals(3, r.stageIndex)
        assertTrue(r.boundaryHit)
    }

    @Test
    fun `边界3点0归高阶缝边`() {
        val r = host.classify(StepInput(StepLimits.B3))
        assertEquals(4, r.stageIndex)
        assertTrue(r.boundaryHit)
    }

    @Test
    fun `边界1点5归高阶上油`() {
        val r = host.classify(StepInput(StepLimits.B4))
        assertEquals(5, r.stageIndex)
        assertTrue(r.boundaryHit)
    }

    @Test
    fun `篾宽为零判非法不抛异常`() {
        val r = host.classify(StepInput(0.0))
        assertTrue(!r.ok)
        assertEquals(0, r.stageIndex)
    }

    @Test
    fun `篾宽为负判非法`() {
        val r = host.classify(StepInput(-2.0))
        assertTrue(!r.ok)
    }

    @Test
    fun `篾宽为NaN返回错误码`() {
        val r = host.classify(StepInput(Double.NaN))
        assertTrue(!r.ok)
        assertEquals(StepLimits.CODE_NOT_FINITE, r.errorCode)
    }

    @Test
    fun `篾宽为无穷大判越界`() {
        val r = host.classify(StepInput(Double.POSITIVE_INFINITY))
        assertTrue(!r.ok)
    }

    @Test
    fun `篾宽超上限判越界`() {
        val r = host.classify(StepInput(40.0))
        assertTrue(!r.ok)
        assertEquals(StepLimits.CODE_OUT_OF_RANGE, r.errorCode)
    }

    @Test
    fun `相同篾宽两次判定幂等`() {
        val a = host.classify(StepInput(4.0))
        val b = host.classify(StepInput(4.0))
        assertEquals(a.stageIndex, b.stageIndex)
        assertEquals(a.bandLabel, b.bandLabel)
    }

    @Test
    fun `空汇总五档计数全零`() {
        val s = stats.summarize(emptyList())
        assertEquals(0, s.total)
        assertEquals(0, s.countStage1)
        assertEquals(0, s.dominantStageIndex)
        assertEquals(0.0, s.averageValidWidth, 1e-12)
    }

    @Test
    fun `汇总五档计数与主力阶正确`() {
        val rs = host.classifyAll(
            listOf(
                StepInput(10.0),
                StepInput(6.0),
                StepInput(6.5),
                StepInput(4.0)
            )
        )
        val s = stats.summarize(rs)
        assertEquals(4, s.validCount)
        assertEquals(1, s.countStage1)
        assertEquals(2, s.countStage2)
        assertEquals(1, s.countStage3)
        assertEquals(2, s.dominantStageIndex)
    }

    @Test
    fun `边界命中计数可统计`() {
        val rs = host.classifyAll(listOf(StepInput(8.0), StepInput(4.0)))
        assertEquals(1, stats.boundaryHitCount(rs))
    }
}
