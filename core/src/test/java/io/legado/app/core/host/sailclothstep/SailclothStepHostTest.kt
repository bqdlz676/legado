package io.legado.app.core.host.sailclothstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 风阶判定测试：覆盖五档落阶、边界归属（下界闭）、非法入参、幂等与分布统计。
 * 边界口径写死：3.0/6.0/10.0/17.0 归入高一档，测试逐条锁定该归属。
 */
class SailclothStepHostTest {

    private val host = SailclothStepHost()

    @Test
    fun `软风档落阶正确`() {
        val model = host.classify(1.0)
        assertTrue(model.isValid)
        assertEquals(SailclothStepModel.BAND_CALM, model.bandIndex)
        assertEquals("软风", model.bandName)
    }

    @Test
    fun `轻风档落阶正确`() {
        val model = host.classify(4.0)
        assertEquals(SailclothStepModel.BAND_LIGHT, model.bandIndex)
    }

    @Test
    fun `和风档落阶正确`() {
        val model = host.classify(8.0)
        assertEquals(SailclothStepModel.BAND_GENTLE, model.bandIndex)
    }

    @Test
    fun `劲风档落阶正确`() {
        val model = host.classify(13.0)
        assertEquals(SailclothStepModel.BAND_FRESH, model.bandIndex)
    }

    @Test
    fun `狂风档落阶正确`() {
        val model = host.classify(20.0)
        assertEquals(SailclothStepModel.BAND_STORM, model.bandIndex)
    }

    @Test
    fun `边界三归轻风`() {
        val model = host.classify(3.0)
        assertEquals(SailclothStepModel.BAND_LIGHT, model.bandIndex)
        assertTrue(model.isBoundary)
    }

    @Test
    fun `边界六归和风`() {
        val model = host.classify(6.0)
        assertEquals(SailclothStepModel.BAND_GENTLE, model.bandIndex)
        assertTrue(model.isBoundary)
    }

    @Test
    fun `边界十归劲风`() {
        val model = host.classify(10.0)
        assertEquals(SailclothStepModel.BAND_FRESH, model.bandIndex)
        assertTrue(model.isBoundary)
    }

    @Test
    fun `边界十七归狂风`() {
        val model = host.classify(17.0)
        assertEquals(SailclothStepModel.BAND_STORM, model.bandIndex)
        assertTrue(model.isBoundary)
    }

    @Test
    fun `边界下方紧邻仍属软风`() {
        val model = host.classify(2.999)
        assertEquals(SailclothStepModel.BAND_CALM, model.bandIndex)
        assertFalse(model.isBoundary)
    }

    @Test
    fun `零风速归软风`() {
        val model = host.classify(0.0)
        assertEquals(SailclothStepModel.BAND_CALM, model.bandIndex)
    }

    @Test
    fun `负风速返回非法`() {
        val model = host.classify(-2.0)
        assertFalse(model.isValid)
        assertEquals(-1, model.bandIndex)
    }

    @Test
    fun `NaN风速返回非法`() {
        val model = host.classify(Double.NaN)
        assertFalse(model.isValid)
    }

    @Test
    fun `同读数两次落阶一致幂等`() {
        val first = host.classify(8.5)
        val second = host.classify(8.5)
        assertEquals(first, second)
    }

    @Test
    fun `空批统计返回全零`() {
        val stats = SailclothStepStats()
        val snapshot = stats.collect(emptyList(), host)
        assertEquals(0, snapshot.totalCount)
        assertEquals(0.0, snapshot.averageSpeed, 1e-9)
        assertEquals(-1, snapshot.dominantBandIndex)
    }

    @Test
    fun `分布计数按档累加`() {
        val stats = SailclothStepStats()
        val models = host.classifyAll(listOf(1.0, 4.0, 4.0, 20.0))
        val snapshot = stats.collect(models, host)
        assertEquals(4, snapshot.validCount)
        assertEquals(1, snapshot.countPerBand[SailclothStepModel.BAND_CALM])
        assertEquals(2, snapshot.countPerBand[SailclothStepModel.BAND_LIGHT])
        assertEquals(1, snapshot.countPerBand[SailclothStepModel.BAND_STORM])
    }

    @Test
    fun `阶次跳变按相邻比较计数`() {
        val models = host.classifyAll(listOf(1.0, 4.0, 5.0, 20.0))
        assertEquals(2, host.countTransitions(models))
    }

    @Test
    fun `狂风判定与海面注记齐备`() {
        val storm = host.classify(25.0)
        assertTrue(host.isStorm(storm))
        assertTrue(storm.seaNote.isNotEmpty())
    }

    // 主路径：轻风档两条读数，档内平均风速为 4.0。
    @Test
    fun `average of light band reads mean speed`() {
        val models = host.classifyAll(listOf(4.0, 4.0))
        assertEquals(4.0, host.averageOfBand(models, SailclothStepModel.BAND_LIGHT), 1e-9)
    }

    // 边界：两条有效读数的风速极差为最大减最小，1.0 与 20.0 相差 19.0。
    @Test
    fun `speed spread is max minus min`() {
        val models = host.classifyAll(listOf(1.0, 20.0))
        assertEquals(19.0, host.speedSpread(models), 1e-9)
    }
}
