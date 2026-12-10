package io.legado.app.core.host.readingcoenatio2

import io.legado.app.core.host.readingcoenatio2.Coenatio2Spec
import io.legado.app.core.host.readingcoenatio2.Readingcoenatio2Event
import io.legado.app.core.host.readingcoenatio2.ReadingCoenatio2Host
import io.legado.app.core.host.readingcoenatio2.Readingcoenatio2Mark
import io.legado.app.core.host.readingcoenatio2.Readingcoenatio2Stage
import io.legado.app.core.host.readingcoenatio2.ReadingCoenatio2Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 餐厅状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 测试框架：org.junit 4（core 仅声明 junit:junit，未引入 kotlin-test）。
 */
class ReadingCoenatio2HostTest {

    @Test
    fun `fresh host starts empty with zero convivial and not drafty`() {
        val h = ReadingCoenatio2Host()
        assertEquals(Readingcoenatio2Stage.Empty, h.stage)
        assertEquals(0f, h.state.convivial, 1e-6f)
        assertFalse(h.state.drafty)
    }

    @Test
    fun `set tables lands ready with configured tables`() {
        val h = ReadingCoenatio2Host()
        h.dispatch(Readingcoenatio2Event.SetTables(7))
        assertEquals(Readingcoenatio2Stage.Ready, h.stage)
        assertEquals(7, h.state.spec.tables)
    }

    @Test
    fun `full fourteen tables and five two hundred court computes full convivial`() {
        val h = ReadingCoenatio2Host()
        h.dispatch(Readingcoenatio2Event.SetTables(14))
        h.dispatch(Readingcoenatio2Event.SetCourt(5200))
        assertEquals(1f, h.state.convivial, 1e-6f)
        assertEquals(Readingcoenatio2Stage.Ready, h.stage)
    }

    @Test
    fun `low two tables and twelve hundred court computes minimal convivial`() {
        val h = ReadingCoenatio2Host()
        h.dispatch(Readingcoenatio2Event.SetTables(2))
        h.dispatch(Readingcoenatio2Event.SetCourt(1200))
        // 判据③下界：2/14×0.5 + 1200/5200×0.5 ≈ 0.1868
        assertEquals(0.1868f, h.state.convivial, 1e-3f)
    }

    @Test
    fun `mid seven tables and thirty two hundred court computes mid convivial`() {
        val h = ReadingCoenatio2Host()
        h.dispatch(Readingcoenatio2Event.SetTables(7))
        h.dispatch(Readingcoenatio2Event.SetCourt(3200))
        // 判据③中值：7/14×0.5 + 3200/5200×0.5 ≈ 0.5577
        assertEquals(0.5577f, h.state.convivial, 1e-3f)
    }

    @Test
    fun `tables below two and above fourteen both clamp`() {
        val h = ReadingCoenatio2Host()
        h.dispatch(Readingcoenatio2Event.SetTables(1))
        assertEquals(2, h.state.spec.tables)
        h.dispatch(Readingcoenatio2Event.SetTables(15))
        assertEquals(14, h.state.spec.tables)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Readingcoenatio2Mark.CLAMPED, h.lastMark)
    }

    @Test
    fun `court below twelve hundred and above fifty two hundred both clamp`() {
        val h = ReadingCoenatio2Host()
        h.dispatch(Readingcoenatio2Event.SetTables(7))
        h.dispatch(Readingcoenatio2Event.SetCourt(1000))
        assertEquals(1200, h.state.spec.courtMm)
        h.dispatch(Readingcoenatio2Event.SetCourt(6000))
        assertEquals(5200, h.state.spec.courtMm)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `court below eighteen hundred marks drafty and counts`() {
        val h = ReadingCoenatio2Host()
        h.dispatch(Readingcoenatio2Event.SetTables(7))
        h.dispatch(Readingcoenatio2Event.SetCourt(1600))
        assertTrue(h.state.drafty)
        assertEquals(1, h.stats.draftyCount)
        assertEquals(Readingcoenatio2Stage.Degraded, h.stage)
        assertEquals(Readingcoenatio2Mark.DRAFTY, h.lastMark)
    }

    @Test
    fun `court at eighteen hundred stays not drafty`() {
        val h = ReadingCoenatio2Host()
        h.dispatch(Readingcoenatio2Event.SetTables(7))
        h.dispatch(Readingcoenatio2Event.SetCourt(1800))
        assertFalse(h.state.drafty)
        assertEquals(0, h.stats.draftyCount)
    }

    @Test
    fun `court before tables is rejected and stays empty`() {
        val h = ReadingCoenatio2Host()
        h.dispatch(Readingcoenatio2Event.SetCourt(3200))
        assertEquals(Readingcoenatio2Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Readingcoenatio2Mark.REJECTED, h.lastMark)
        assertEquals(0, h.state.spec.courtMm)
    }

    @Test
    fun `tables alone does not mark drafty`() {
        // 二阶守卫：首字段刚设、庭院宽仍为默认值时，不得误判穿风。
        val h = ReadingCoenatio2Host()
        h.dispatch(Readingcoenatio2Event.SetTables(7))
        assertFalse(h.state.drafty)
        assertEquals(0, h.stats.draftyCount)
    }

    @Test
    fun `repeated same tables is idempotent and state unchanged`() {
        val h = ReadingCoenatio2Host()
        h.dispatch(Readingcoenatio2Event.SetTables(7))
        h.dispatch(Readingcoenatio2Event.SetCourt(3200))
        val before = h.state.convivial
        h.dispatch(Readingcoenatio2Event.SetTables(7))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Readingcoenatio2Mark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.convivial, 1e-6f)
        assertEquals(7, h.state.spec.tables)
    }

    @Test
    fun `repeated same court is idempotent`() {
        val h = ReadingCoenatio2Host()
        h.dispatch(Readingcoenatio2Event.SetTables(7))
        h.dispatch(Readingcoenatio2Event.SetCourt(3200))
        h.dispatch(Readingcoenatio2Event.SetCourt(3200))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(3200, h.state.spec.courtMm)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingCoenatio2Host()
        h.dispatch(Readingcoenatio2Event.SetTables(1))
        h.dispatch(Readingcoenatio2Event.SetCourt(6000))
        h.dispatch(Readingcoenatio2Event.Reset)
        assertEquals(Readingcoenatio2Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.tables)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ReadingCoenatio2Host()
        h.dispatch(Readingcoenatio2Event.SetTables(1))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ReadingCoenatio2Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `clamped tables keeps degraded stage`() {
        val h = ReadingCoenatio2Host()
        h.dispatch(Readingcoenatio2Event.SetTables(15))
        assertEquals(Readingcoenatio2Stage.Degraded, h.stage)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `in range pair lands ready and counts success`() {
        val h = ReadingCoenatio2Host()
        h.dispatch(Readingcoenatio2Event.SetTables(7))
        h.dispatch(Readingcoenatio2Event.SetCourt(3200))
        assertEquals(Readingcoenatio2Stage.Ready, h.stage)
        assertEquals(2, h.stats.successCount)
        assertEquals(Readingcoenatio2Mark.PLAIN, h.lastMark)
    }

    @Test
    fun `spec snapshot matches dispatched pair`() {
        val h = ReadingCoenatio2Host()
        h.dispatch(Readingcoenatio2Event.SetTables(9))
        h.dispatch(Readingcoenatio2Event.SetCourt(2400))
        assertEquals(Coenatio2Spec(tables = 9, courtMm = 2400), h.state.spec)
    }
}
