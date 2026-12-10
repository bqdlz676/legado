package io.legado.app.core.host.readingthermae2

import io.legado.app.core.host.readingthermae2.Readingthermae2Event
import io.legado.app.core.host.readingthermae2.ReadingThermae2Host
import io.legado.app.core.host.readingthermae2.Readingthermae2Mark
import io.legado.app.core.host.readingthermae2.Readingthermae2Stage
import io.legado.app.core.host.readingthermae2.ReadingThermae2Stats
import io.legado.app.core.host.readingthermae2.Thermae2Spec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 浴场状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 测试框架：org.junit 4（core 仅声明 junit:junit，未引入 kotlin-test）。
 */
class ReadingThermae2HostTest {

    @Test
    fun `fresh host starts empty with zero steam and not chilly`() {
        val h = ReadingThermae2Host()
        assertEquals(Readingthermae2Stage.Empty, h.stage)
        assertEquals(0f, h.state.steam, 1e-6f)
        assertFalse(h.state.chilly)
    }

    @Test
    fun `set pools lands ready with configured pools`() {
        val h = ReadingThermae2Host()
        h.dispatch(Readingthermae2Event.SetPools(5))
        assertEquals(Readingthermae2Stage.Ready, h.stage)
        assertEquals(5, h.state.spec.pools)
    }

    @Test
    fun `full eight pools and seven thousand hall computes full steam`() {
        val h = ReadingThermae2Host()
        h.dispatch(Readingthermae2Event.SetPools(8))
        h.dispatch(Readingthermae2Event.SetHall(7000))
        assertEquals(1f, h.state.steam, 1e-6f)
        assertEquals(Readingthermae2Stage.Ready, h.stage)
    }

    @Test
    fun `low two pools and fifteen hundred hall computes minimal steam`() {
        val h = ReadingThermae2Host()
        h.dispatch(Readingthermae2Event.SetPools(2))
        h.dispatch(Readingthermae2Event.SetHall(1500))
        // 判据③下界：2/8×0.4 + 1500/7000×0.6 ≈ 0.2286
        assertEquals(0.2286f, h.state.steam, 1e-3f)
    }

    @Test
    fun `mid five pools and forty two fifty hall computes mid steam`() {
        val h = ReadingThermae2Host()
        h.dispatch(Readingthermae2Event.SetPools(5))
        h.dispatch(Readingthermae2Event.SetHall(4250))
        // 判据③中值：5/8×0.4 + 4250/7000×0.6 ≈ 0.6143
        assertEquals(0.6143f, h.state.steam, 1e-3f)
    }

    @Test
    fun `pools below two and above eight both clamp`() {
        val h = ReadingThermae2Host()
        h.dispatch(Readingthermae2Event.SetPools(1))
        assertEquals(2, h.state.spec.pools)
        h.dispatch(Readingthermae2Event.SetPools(9))
        assertEquals(8, h.state.spec.pools)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Readingthermae2Mark.CLAMPED, h.lastMark)
    }

    @Test
    fun `hall below fifteen hundred and above seven thousand both clamp`() {
        val h = ReadingThermae2Host()
        h.dispatch(Readingthermae2Event.SetPools(5))
        h.dispatch(Readingthermae2Event.SetHall(1000))
        assertEquals(1500, h.state.spec.hallMm)
        h.dispatch(Readingthermae2Event.SetHall(8000))
        assertEquals(7000, h.state.spec.hallMm)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `hall below twenty two hundred marks chilly and counts`() {
        val h = ReadingThermae2Host()
        h.dispatch(Readingthermae2Event.SetPools(5))
        h.dispatch(Readingthermae2Event.SetHall(2000))
        assertTrue(h.state.chilly)
        assertEquals(1, h.stats.chillyCount)
        assertEquals(Readingthermae2Stage.Degraded, h.stage)
        assertEquals(Readingthermae2Mark.CHILLY, h.lastMark)
    }

    @Test
    fun `hall at twenty two hundred stays not chilly`() {
        val h = ReadingThermae2Host()
        h.dispatch(Readingthermae2Event.SetPools(5))
        h.dispatch(Readingthermae2Event.SetHall(2200))
        assertFalse(h.state.chilly)
        assertEquals(0, h.stats.chillyCount)
    }

    @Test
    fun `hall before pools is rejected and stays empty`() {
        val h = ReadingThermae2Host()
        h.dispatch(Readingthermae2Event.SetHall(4250))
        assertEquals(Readingthermae2Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Readingthermae2Mark.REJECTED, h.lastMark)
        assertEquals(0, h.state.spec.hallMm)
    }

    @Test
    fun `pools alone does not mark chilly`() {
        // 二阶守卫：首字段刚设、厅宽仍为默认值时，不得误判寒冷。
        val h = ReadingThermae2Host()
        h.dispatch(Readingthermae2Event.SetPools(5))
        assertFalse(h.state.chilly)
        assertEquals(0, h.stats.chillyCount)
    }

    @Test
    fun `repeated same pools is idempotent and state unchanged`() {
        val h = ReadingThermae2Host()
        h.dispatch(Readingthermae2Event.SetPools(5))
        h.dispatch(Readingthermae2Event.SetHall(4250))
        val before = h.state.steam
        h.dispatch(Readingthermae2Event.SetPools(5))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Readingthermae2Mark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.steam, 1e-6f)
        assertEquals(5, h.state.spec.pools)
    }

    @Test
    fun `repeated same hall is idempotent`() {
        val h = ReadingThermae2Host()
        h.dispatch(Readingthermae2Event.SetPools(5))
        h.dispatch(Readingthermae2Event.SetHall(4250))
        h.dispatch(Readingthermae2Event.SetHall(4250))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(4250, h.state.spec.hallMm)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingThermae2Host()
        h.dispatch(Readingthermae2Event.SetPools(1))
        h.dispatch(Readingthermae2Event.SetHall(8000))
        h.dispatch(Readingthermae2Event.Reset)
        assertEquals(Readingthermae2Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.pools)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ReadingThermae2Host()
        h.dispatch(Readingthermae2Event.SetPools(1))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ReadingThermae2Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `clamped pools keeps degraded stage`() {
        val h = ReadingThermae2Host()
        h.dispatch(Readingthermae2Event.SetPools(9))
        assertEquals(Readingthermae2Stage.Degraded, h.stage)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `in range pair lands ready and counts success`() {
        val h = ReadingThermae2Host()
        h.dispatch(Readingthermae2Event.SetPools(5))
        h.dispatch(Readingthermae2Event.SetHall(4250))
        assertEquals(Readingthermae2Stage.Ready, h.stage)
        assertEquals(2, h.stats.successCount)
        assertEquals(Readingthermae2Mark.PLAIN, h.lastMark)
    }

    @Test
    fun `spec snapshot matches dispatched pair`() {
        val h = ReadingThermae2Host()
        h.dispatch(Readingthermae2Event.SetPools(6))
        h.dispatch(Readingthermae2Event.SetHall(3000))
        assertEquals(Thermae2Spec(pools = 6, hallMm = 3000), h.state.spec)
    }

    // 主路径：成对合规输入各计一次事件，eventTotal=2。
    @Test
    fun `event total accumulates on accepted pair`() {
        val h = ReadingThermae2Host()
        h.dispatch(Readingthermae2Event.SetPools(5))
        h.dispatch(Readingthermae2Event.SetHall(4250))
        assertEquals(2, h.stats.eventTotal)
    }

    // 边界：只设中位池数 5、厅宽未设取 0，氤氲 = 5/8×0.4 + 0/7000×0.6 = 0.25；厅宽未设前不判寒冷。
    @Test
    fun `pools only blends zero hall part`() {
        val h = ReadingThermae2Host()
        h.dispatch(Readingthermae2Event.SetPools(5))
        assertEquals(0.25f, h.state.steam, 1e-6f)
        assertFalse(h.state.chilly)
    }
}
