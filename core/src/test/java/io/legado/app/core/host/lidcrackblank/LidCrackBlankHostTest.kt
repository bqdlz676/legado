package io.legado.app.core.host.lidcrackblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 六种兜底自测。
 * 覆盖：六类工厂各出确定对象、派生量安全缺省、全量清单、幂等、统计入账与空态。
 */
class LidCrackBlankHostTest {

    private val host = LidCrackBlankHost()

    @Test
    fun `空盒身兜底返回类别一对象`() {
        val m = host.emptyBody()
        assertNotNull(m)
        assertEquals(BLANK_EMPTY_BODY, m.kind)
        assertEquals(0.0, m.diameterMm, 1e-12)
    }

    @Test
    fun `零盒径兜底返回类别二对象`() {
        val m = host.zeroDiameter()
        assertNotNull(m)
        assertEquals(BLANK_ZERO_DIAMETER, m.kind)
        assertEquals(0.0, m.diameterMm, 1e-12)
    }

    @Test
    fun `负盒深兜底返回类别三且深度为负`() {
        val m = host.negativeDepth()
        assertNotNull(m)
        assertEquals(BLANK_NEG_DEPTH, m.kind)
        assertTrue(m.depthMm < 0.0)
    }

    @Test
    fun `全 NaN 兜底对象非空且尺寸为 NaN`() {
        val m = host.allNaN()
        assertNotNull(m)
        assertEquals(BLANK_ALL_NAN, m.kind)
        assertTrue(m.diameterMm.isNaN())
        assertTrue(m.depthMm.isNaN())
        assertTrue(m.lidDiameterMm.isNaN())
    }

    @Test
    fun `极巨兜底返回类别五且超上限`() {
        val m = host.tooHuge()
        assertNotNull(m)
        assertEquals(BLANK_TOO_HUGE, m.kind)
        assertTrue(m.diameterMm > REFERENCE_MAX_MM)
    }

    @Test
    fun `极微兜底返回类别六且低于下限`() {
        val m = host.tooTiny()
        assertNotNull(m)
        assertEquals(BLANK_TOO_TINY, m.kind)
        assertTrue(m.diameterMm < REFERENCE_MIN_MM)
    }

    @Test
    fun `六种兜底派生量恒为安全缺省`() {
        for (m in host.allFallbacks()) {
            assertEquals(0.0, m.capacityMl, 1e-12)
            assertEquals(0.0, m.rimWidthMm, 1e-12)
            assertEquals(0L, m.stamps)
        }
    }

    @Test
    fun `全量兜底清单固定六条`() {
        val all = host.allFallbacks()
        assertEquals(6, all.size)
        assertEquals(BLANK_EMPTY_BODY, all[0].kind)
        assertEquals(BLANK_TOO_TINY, all[5].kind)
    }

    @Test
    fun `重复调用同一兜底取值幂等`() {
        val first = host.allNaN()
        val second = host.allNaN()
        assertEquals(first.kind, second.kind)
        assertEquals(first.note, second.note)
    }

    @Test
    fun `负深兜底不抛异常且可入账`() {
        val m = host.negativeDepth()
        assertTrue(m.note.isNotBlank())
    }

    @Test
    fun `极巨兜底不抛异常`() {
        val m = host.tooHuge()
        assertTrue(m.note.isNotBlank())
    }

    @Test
    fun `统计按类别分别命中`() {
        val stats = LidCrackBlankStats()
        host.allFallbacks().forEach { stats.record(it) }
        val s = stats.snapshot()
        assertEquals(6, s.total)
        assertEquals(1, stats.countOf(BLANK_EMPTY_BODY))
        assertEquals(1, stats.countOf(BLANK_ALL_NAN))
    }

    @Test
    fun `统计高频类别取命中最多者`() {
        val stats = LidCrackBlankStats()
        stats.record(host.zeroDiameter())
        stats.record(host.zeroDiameter())
        stats.record(host.tooTiny())
        assertEquals(BLANK_ZERO_DIAMETER, stats.snapshot().dominantKind)
    }

    @Test
    fun `统计空态全零`() {
        val stats = LidCrackBlankStats()
        val s = stats.snapshot()
        assertEquals(0, s.total)
        assertEquals(0, s.dominantKind)
    }

    @Test
    fun `统计重置后计数归零`() {
        val stats = LidCrackBlankStats()
        stats.record(host.emptyBody())
        stats.reset()
        assertEquals(0, stats.snapshot().total)
    }

    @Test
    fun `越界类别码查询返回零`() {
        val stats = LidCrackBlankStats()
        assertEquals(0, stats.countOf(99))
    }

    @Test
    fun `未知类别码分派回空盒身`() {
        assertEquals(BLANK_EMPTY_BODY, host.resolve(99).kind)
    }

    @Test
    fun `工艺档内尺寸归类为清洁哨兵`() {
        assertEquals(BLANK_CLEAN, host.kindOf(100.0, 50.0, 100.0))
    }

    @Test
    fun `越界类别说明文案为空串`() {
        assertEquals("", host.describe(99))
    }

    @Test
    fun `清洁哨兵不属于六类兜底`() {
        assertFalse(host.isFallback(BLANK_CLEAN))
        assertTrue(host.isFallback(BLANK_TOO_HUGE))
    }

    @Test
    fun `空账类别占比回零`() {
        val stats = LidCrackBlankStats()
        assertEquals(0.0, stats.ratioOf(BLANK_ZERO_DIAMETER), 1e-12)
    }

    @Test
    fun `未命中类别列入零档列表`() {
        val stats = LidCrackBlankStats()
        stats.record(host.zeroDiameter())
        assertTrue(stats.zeroKinds().contains(BLANK_ALL_NAN))
        assertFalse(stats.zeroKinds().contains(BLANK_ZERO_DIAMETER))
    }

    @Test
    fun `sanitize all zero body and negative depth branches`() {
        assertEquals(BLANK_EMPTY_BODY, host.kindOf(0.0, 0.0, 0.0))
        assertEquals(BLANK_NEG_DEPTH, host.kindOf(100.0, -1.0, 100.0))
    }

    @Test
    fun `stats ratio and ratios sum`() {
        val stats = LidCrackBlankStats()
        host.allFallbacks().forEach { stats.record(it) }
        assertEquals(1.0 / 6.0, stats.ratioOf(BLANK_ZERO_DIAMETER), 1e-12)
        assertEquals(1.0, stats.ratiosSum(), 1e-12)
    }

    @Test
    fun `default dimensions triple for kind`() {
        val triple = host.defaultDimensions(BLANK_ZERO_DIAMETER)
        assertEquals(0.0, triple.first, 1e-12)
        assertEquals(REFERENCE_MIN_MM, triple.second, 1e-12)
    }
}
