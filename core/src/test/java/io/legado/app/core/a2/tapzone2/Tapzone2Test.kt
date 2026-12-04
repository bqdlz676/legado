package io.legado.app.core.a2.tapzone2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 点击区域分区/命中/统计单测：锁定五区划分、角部重叠归内区、画布外缝隙最近区提示、
 * 负宽非法与上下栏争抢口径、分区计数对账与空集归零。
 * 纯 JVM，无 android / ui 依赖。
 */
class Tapzone2Test {

    private fun plan() = Zone.define(
        width = 300.0,
        height = 400.0,
        sideWidth = 40.0,
        topHeight = 60.0,
        bottomHeight = 60.0,
    )

    @Test
    fun `valid plan defined with strips`() {
        // 断言①：尺寸齐全且栏高不超画布，规格判 Defined。
        assertTrue(plan() is ZonePlan.Defined)
    }

    @Test
    fun `negative side width marked invalid`() {
        // 断言②：侧栏宽为负判 invalid；零宽不算非法，可退化为纯中央。
        val bad = Zone.define(300.0, 400.0, sideWidth = -1.0, topHeight = 60.0, bottomHeight = 60.0)
        assertTrue(bad is ZonePlan.Invalid)
        val zero = Zone.define(300.0, 400.0, sideWidth = 0.0, topHeight = 60.0, bottomHeight = 60.0)
        assertTrue(zero is ZonePlan.Defined)
    }

    @Test
    fun `non positive canvas marked invalid`() {
        // 断言③：画布宽或高 <=0 判 invalid，落点判定不进行。
        assertTrue(Zone.define(0.0, 400.0, 40.0, 60.0, 60.0) is ZonePlan.Invalid)
        assertTrue(Zone.define(300.0, -5.0, 40.0, 60.0, 60.0) is ZonePlan.Invalid)
    }

    @Test
    fun `strips exceeding height marked invalid`() {
        // 断言④：上下栏高合计超画布高，两路争抢口径不可定，判 invalid。
        val bad = Zone.define(300.0, 100.0, 40.0, topHeight = 70.0, bottomHeight = 60.0)
        assertTrue(bad is ZonePlan.Invalid)
    }

    @Test
    fun `hit left strip`() {
        // 断言⑤：左栏内命中 LEFT，非重叠。
        val hit = Hit.test(plan(), x = 20.0, y = 200.0)
        assertEquals(TapZone.LEFT, (hit as HitOutcome.Hit).zone)
        assertFalse(hit.overlap)
    }

    @Test
    fun `hit right strip`() {
        // 断言⑥：右栏内命中 RIGHT。
        val hit = Hit.test(plan(), x = 290.0, y = 200.0)
        assertEquals(TapZone.RIGHT, (hit as HitOutcome.Hit).zone)
    }

    @Test
    fun `hit top strip`() {
        // 断言⑦：上栏内命中 TOP。
        val hit = Hit.test(plan(), x = 150.0, y = 20.0)
        assertEquals(TapZone.TOP, (hit as HitOutcome.Hit).zone)
    }

    @Test
    fun `hit bottom strip`() {
        // 断言⑧：下栏内命中 BOTTOM。
        val hit = Hit.test(plan(), x = 150.0, y = 390.0)
        assertEquals(TapZone.BOTTOM, (hit as HitOutcome.Hit).zone)
    }

    @Test
    fun `hit center remainder`() {
        // 断言⑨：既不在侧栏也不在上下栏，落中央 CENTER。
        val hit = Hit.test(plan(), x = 150.0, y = 200.0)
        assertEquals(TapZone.CENTER, (hit as HitOutcome.Hit).zone)
    }

    @Test
    fun `corner overlap assigned to inner center flagged`() {
        // 断言⑩：侧栏与上栏角部重叠处归内区中央，标 overlap 留痕。
        val hit = Hit.test(plan(), x = 20.0, y = 20.0)
        val center = hit as HitOutcome.Hit
        assertEquals(TapZone.CENTER, center.zone)
        assertTrue(center.overlap)
    }

    @Test
    fun `outside left edge misses and hints left`() {
        // 断言⑪：画布外左侧标 miss，最近区提示 LEFT。
        val hit = Hit.test(plan(), x = -10.0, y = 200.0)
        assertTrue(hit is HitOutcome.Miss)
        assertEquals(TapZone.LEFT, (hit as HitOutcome.Miss).nearest)
    }

    @Test
    fun `outside top edge misses and hints top`() {
        // 断言⑫：画布外上方标 miss，最近区提示 TOP。
        val hit = Hit.test(plan(), x = 150.0, y = -10.0)
        assertTrue(hit is HitOutcome.Miss)
        assertEquals(TapZone.TOP, (hit as HitOutcome.Miss).nearest)
    }

    @Test
    fun `hit on invalid plan returns invalid`() {
        // 断言⑬：规格非法时落点判定直接返 Invalid，不推距离。
        val bad = Zone.define(300.0, 400.0, -1.0, 60.0, 60.0)
        assertTrue(Hit.test(bad, 10.0, 10.0) is HitOutcome.Invalid)
    }

    @Test
    fun `stats tally zones miss overlap invalid`() {
        // 断言⑭：分区命中、缝隙、重叠、非法四路入账，快照对账一致。
        val recorder = TapStatsRecorder()
        recorder.addHit(Hit.test(plan(), 20.0, 200.0))
        recorder.addHit(Hit.test(plan(), 20.0, 20.0))
        recorder.addHit(Hit.test(plan(), -10.0, 200.0))
        recorder.addHit(Hit.test(Zone.define(0.0, 1.0, 1.0, 1.0, 1.0), 1.0, 1.0))
        val stats = recorder.snapshot()
        assertEquals(4, stats.tapCount)
        assertEquals(1, stats.leftCount)
        assertEquals(1, stats.overlapCount)
        assertEquals(1, stats.missCount)
        assertEquals(1, stats.invalidCount)
    }

    @Test
    fun `stats empty baseline all zero`() {
        // 断言⑮：空基线归零。
        val stats = TapStats.Empty
        assertEquals(0, stats.tapCount)
        assertEquals(0, stats.missCount)
        assertEquals(0, stats.overlapCount)
        assertEquals(0, stats.invalidCount)
    }
}
