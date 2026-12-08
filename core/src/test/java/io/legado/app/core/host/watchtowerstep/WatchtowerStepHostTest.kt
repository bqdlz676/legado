package io.legado.app.core.host.watchtowerstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 防御层级单测：覆盖五阶落阶、边界值归属（恰达阈值归高阶）、非法入参、缺口、幂等与对照。
 */
class WatchtowerStepHostTest {

    private val host = WatchtowerStepHost()
    private val stats = WatchtowerStepStats()

    @Test
    fun `全零要素落单墙阶`() {
        val out = host.evaluate(StepInput(0, 0, 0, 0))
        assertTrue(out.ok)
        assertEquals(StepSpec.TIER_PLAIN, out.tier)
        assertEquals("单墙", out.tierName)
    }

    @Test
    fun `两道墙落双墙阶`() {
        val out = host.evaluate(StepInput(2, 0, 0, 0))
        assertEquals(StepSpec.TIER_DOUBLE, out.tier)
    }

    @Test
    fun `两座角楼落角楼阶`() {
        val out = host.evaluate(StepInput(0, 2, 0, 0))
        assertEquals(StepSpec.TIER_TOWERED, out.tier)
    }

    @Test
    fun `枪眼恰十孔归高阶枪眼阶`() {
        val out = host.evaluate(StepInput(0, 0, 10, 0))
        assertEquals(StepSpec.TIER_LOOPHOLED, out.tier)
    }

    @Test
    fun `枪眼九孔未达枪眼阶`() {
        val out = host.evaluate(StepInput(0, 0, 9, 0))
        assertTrue(out.tier < StepSpec.TIER_LOOPHOLED)
    }

    @Test
    fun `两重围落多重围阶`() {
        val out = host.evaluate(StepInput(0, 0, 0, 2))
        assertEquals(StepSpec.TIER_MULTI, out.tier)
    }

    @Test
    fun `多要素并存取最高阶`() {
        val out = host.evaluate(StepInput(2, 5, 0, 0))
        assertEquals(StepSpec.TIER_TOWERED, out.tier)
    }

    @Test
    fun `一道墙归低阶单墙`() {
        val out = host.evaluate(StepInput(1, 0, 0, 0))
        assertEquals(StepSpec.TIER_PLAIN, out.tier)
    }

    @Test
    fun `一座角楼归低阶`() {
        val out = host.evaluate(StepInput(0, 1, 0, 0))
        assertTrue(out.tier < StepSpec.TIER_TOWERED)
    }

    @Test
    fun `单重围归低阶本体`() {
        val out = host.evaluate(StepInput(0, 0, 0, 1))
        assertTrue(out.tier < StepSpec.TIER_MULTI)
    }

    @Test
    fun `负要素返回非法错误码不抛异常`() {
        val out = host.evaluate(StepInput(-1, 0, 0, 0))
        assertTrue(!out.ok)
        assertEquals(StepCode.NEGATIVE_ELEMENT, out.code)
    }

    @Test
    fun `未达标要素缺口数正确`() {
        val out = host.evaluate(StepInput(1, 0, 0, 0))
        val layers = out.hits.first { it.element == DefenseElement.WALL_LAYERS }
        assertEquals(1, layers.gap)
    }

    @Test
    fun `同输入两次落阶一致幂等`() {
        val first = host.evaluate(StepInput(2, 2, 10, 1))
        val second = host.evaluate(StepInput(2, 2, 10, 1))
        assertEquals(first.tier, second.tier)
        assertEquals(first.reachedElementCount, second.reachedElementCount)
    }

    @Test
    fun `阶名对五阶都非空`() {
        for (tier in 0..StepSpec.MAX_TIER) {
            assertTrue(host.tierName(tier).isNotBlank())
        }
    }

    @Test
    fun `枪眼十一孔与十孔同阶不连升`() {
        val ten = host.evaluate(StepInput(0, 0, 10, 0))
        val eleven = host.evaluate(StepInput(0, 0, 11, 0))
        assertEquals(ten.tier, eleven.tier)
    }

    @Test
    fun `强度归一化等于阶数除以最高阶`() {
        val out = host.evaluate(StepInput(0, 0, 0, 2))
        val derived = stats.derive(out)
        assertEquals(StepSpec.TIER_MULTI.toDouble() / StepSpec.MAX_TIER, derived.strength, 1e-9)
    }

    @Test
    fun `边界表含四要素且归属理由非空`() {
        val table = host.boundaryTable()
        assertEquals(4, table.size)
        assertTrue(table.all { it.reason.isNotBlank() && it.attribution.isNotBlank() })
    }

    @Test
    fun `两阶对照强弱方向正确`() {
        val strong = host.evaluate(StepInput(0, 0, 0, 2))
        val weak = host.evaluate(StepInput(1, 0, 0, 0))
        val compare = stats.compare(strong, weak)
        assertTrue(compare.delta > 0)
        assertEquals("更强", compare.relation)
    }

    @Test
    fun `超配要素返回上限错误码不抛异常`() {
        val out = host.evaluate(StepInput(0, 13, 0, 0))
        assertTrue(!out.ok)
        assertEquals(StepCode.ELEMENT_OVER_CAP, out.code)
    }

    @Test
    fun `max tier derive leaves next tier empty and gap zero`() {
        val out = host.evaluate(StepInput(0, 0, 0, 2))
        val derived = stats.derive(out)
        assertTrue(derived.isMaxTier)
        assertEquals("", derived.nextTierName)
        assertEquals(0, derived.nextTierGap)
    }

    @Test
    fun `element coverage equals reached over four`() {
        val out = host.evaluate(StepInput(2, 0, 0, 2))
        assertEquals(0.5, stats.elementCoverage(out), 1e-9)
    }

    @Test
    fun `invalid output derive falls back to safe defaults`() {
        val out = host.evaluate(StepInput(-1, 0, 0, 0))
        val derived = stats.derive(out)
        assertEquals(0.0, derived.strength, 1e-9)
        assertEquals(0, derived.reachedCount)
    }
}
