package io.legado.app.core.host.shelfstylobate2

import io.legado.app.core.host.shelfstylobate2.Shelfstylobate2Event
import io.legado.app.core.host.shelfstylobate2.ShelfStylobate2Host
import io.legado.app.core.host.shelfstylobate2.Shelfstylobate2Mark
import io.legado.app.core.host.shelfstylobate2.Shelfstylobate2Stage
import io.legado.app.core.host.shelfstylobate2.ShelfStylobate2Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 柱础台状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 测试框架：org.junit 4（core 仅声明 junit:junit，未引入 kotlin-test）。
 */
class ShelfStylobate2HostTest {

    @Test
    fun `fresh host starts empty with zero footing and not shallow`() {
        val h = ShelfStylobate2Host()
        assertEquals(Shelfstylobate2Stage.Empty, h.stage)
        assertEquals(0f, h.state.footing, 1e-6f)
        assertFalse(h.state.shallow)
    }

    @Test
    fun `set columns lands ready with configured columns`() {
        val h = ShelfStylobate2Host()
        h.dispatch(Shelfstylobate2Event.SetColumns(6))
        assertEquals(Shelfstylobate2Stage.Ready, h.stage)
        assertEquals(6, h.state.spec.columns)
    }

    @Test
    fun `full twelve columns and eleven hundred base computes full footing`() {
        val h = ShelfStylobate2Host()
        h.dispatch(Shelfstylobate2Event.SetColumns(12))
        h.dispatch(Shelfstylobate2Event.SetBase(1100))
        assertEquals(1f, h.state.footing, 1e-6f)
        assertEquals(Shelfstylobate2Stage.Ready, h.stage)
    }

    @Test
    fun `low two columns and two hundred base computes minimal footing`() {
        val h = ShelfStylobate2Host()
        h.dispatch(Shelfstylobate2Event.SetColumns(2))
        h.dispatch(Shelfstylobate2Event.SetBase(200))
        // 判据③下界：2/12×0.4 + 200/1100×0.6 ≈ 0.1758
        assertEquals(0.1758f, h.state.footing, 1e-3f)
    }

    @Test
    fun `mid six columns and seven hundred base computes mid footing`() {
        val h = ShelfStylobate2Host()
        h.dispatch(Shelfstylobate2Event.SetColumns(6))
        h.dispatch(Shelfstylobate2Event.SetBase(700))
        // 判据③中值：6/12×0.4 + 700/1100×0.6 ≈ 0.5818
        assertEquals(0.5818f, h.state.footing, 1e-3f)
    }

    @Test
    fun `columns below two and above twelve both clamp`() {
        val h = ShelfStylobate2Host()
        h.dispatch(Shelfstylobate2Event.SetColumns(1))
        assertEquals(2, h.state.spec.columns)
        h.dispatch(Shelfstylobate2Event.SetColumns(13))
        assertEquals(12, h.state.spec.columns)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Shelfstylobate2Mark.CLAMPED, h.lastMark)
    }

    @Test
    fun `base below two hundred and above eleven hundred both clamp`() {
        val h = ShelfStylobate2Host()
        h.dispatch(Shelfstylobate2Event.SetColumns(6))
        h.dispatch(Shelfstylobate2Event.SetBase(100))
        assertEquals(200, h.state.spec.baseMm)
        h.dispatch(Shelfstylobate2Event.SetBase(1200))
        assertEquals(1100, h.state.spec.baseMm)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `base below three hundred marks shallow and counts`() {
        val h = ShelfStylobate2Host()
        h.dispatch(Shelfstylobate2Event.SetColumns(6))
        h.dispatch(Shelfstylobate2Event.SetBase(280))
        assertTrue(h.state.shallow)
        assertEquals(1, h.stats.shallowCount)
        assertEquals(Shelfstylobate2Stage.Degraded, h.stage)
        assertEquals(Shelfstylobate2Mark.SHALLOW, h.lastMark)
    }

    @Test
    fun `base at three hundred stays not shallow`() {
        val h = ShelfStylobate2Host()
        h.dispatch(Shelfstylobate2Event.SetColumns(6))
        h.dispatch(Shelfstylobate2Event.SetBase(300))
        assertFalse(h.state.shallow)
        assertEquals(0, h.stats.shallowCount)
    }

    @Test
    fun `repeated same columns is idempotent and state unchanged`() {
        val h = ShelfStylobate2Host()
        h.dispatch(Shelfstylobate2Event.SetColumns(6))
        h.dispatch(Shelfstylobate2Event.SetBase(700))
        val before = h.state.footing
        h.dispatch(Shelfstylobate2Event.SetColumns(6))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Shelfstylobate2Mark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.footing, 1e-6f)
        assertEquals(6, h.state.spec.columns)
    }

    @Test
    fun `repeated same base is idempotent`() {
        val h = ShelfStylobate2Host()
        h.dispatch(Shelfstylobate2Event.SetColumns(6))
        h.dispatch(Shelfstylobate2Event.SetBase(700))
        h.dispatch(Shelfstylobate2Event.SetBase(700))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(700, h.state.spec.baseMm)
    }

    @Test
    fun `base before columns is rejected and stays empty`() {
        val h = ShelfStylobate2Host()
        h.dispatch(Shelfstylobate2Event.SetBase(700))
        assertEquals(Shelfstylobate2Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Shelfstylobate2Mark.REJECTED, h.lastMark)
        assertEquals(0, h.state.spec.baseMm)
    }

    @Test
    fun `columns alone does not mark shallow`() {
        // 二阶守卫：首字段刚设、基座宽仍为默认值时，不得误判浅埋。
        val h = ShelfStylobate2Host()
        h.dispatch(Shelfstylobate2Event.SetColumns(6))
        assertFalse(h.state.shallow)
        assertEquals(0, h.stats.shallowCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfStylobate2Host()
        h.dispatch(Shelfstylobate2Event.SetColumns(1))
        h.dispatch(Shelfstylobate2Event.SetBase(1200))
        h.dispatch(Shelfstylobate2Event.Reset)
        assertEquals(Shelfstylobate2Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.columns)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ShelfStylobate2Host()
        h.dispatch(Shelfstylobate2Event.SetColumns(1))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ShelfStylobate2Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `clamped columns keeps degraded stage`() {
        val h = ShelfStylobate2Host()
        h.dispatch(Shelfstylobate2Event.SetColumns(13))
        assertEquals(Shelfstylobate2Stage.Degraded, h.stage)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `in range pair lands ready and counts success`() {
        val h = ShelfStylobate2Host()
        h.dispatch(Shelfstylobate2Event.SetColumns(6))
        h.dispatch(Shelfstylobate2Event.SetBase(700))
        assertEquals(Shelfstylobate2Stage.Ready, h.stage)
        assertEquals(2, h.stats.successCount)
        assertEquals(Shelfstylobate2Mark.PLAIN, h.lastMark)
    }
}
