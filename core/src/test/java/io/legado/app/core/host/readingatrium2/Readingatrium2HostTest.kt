package io.legado.app.core.host.readingatrium2

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

/**
 * 中庭状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class Readingatrium2HostTest {

    private fun fresh() = Readingatrium2Host(AtriumSpec(floorLevels = 3, skylightLevel = 0.5f))

    @Test
    fun `判据6 初始为 Ground 在席零且日照回读种子`() {
        val h = fresh()
        assertEquals(AtriumStage.Ground, h.stage)
        assertEquals(0, h.state.occupied)
        assertEquals(0.5f, h.state.daylight, 1e-6f)
    }

    @Test
    fun `判据1 构造楼层数小于一抛 IllegalArgumentException`() {
        var thrown = false
        try {
            AtriumSpec(floorLevels = 0, skylightLevel = 0.5f)
        } catch (e: IllegalArgumentException) {
            thrown = true
        }
        assertTrue(thrown)
    }

    @Test
    fun `判据1 构造楼层数大于三十抛 IllegalArgumentException`() {
        var thrown = false
        try {
            AtriumSpec(floorLevels = 31, skylightLevel = 0.5f)
        } catch (e: IllegalArgumentException) {
            thrown = true
        }
        assertTrue(thrown)
    }

    @Test
    fun `判据2 构造天窗越界抛 IllegalArgumentException`() {
        var thrown = false
        try {
            AtriumSpec(floorLevels = 3, skylightLevel = 1.4f)
        } catch (e: IllegalArgumentException) {
            thrown = true
        }
        assertTrue(thrown)
    }

    @Test
    fun `判据3 登楼人数加一且入 Ascending`() {
        val h = fresh()
        h.dispatch(AtriumEvent.Ascend)
        assertEquals(1, h.state.occupied)
        assertEquals(AtriumStage.Ascending, h.stage)
    }

    @Test
    fun `判据3 登楼封顶不再累加`() {
        val h = fresh()
        repeat(3) { h.dispatch(AtriumEvent.Ascend) }
        assertEquals(3, h.state.occupied)
        // 第四次登楼已到顶，幂等不加人。
        h.dispatch(AtriumEvent.Ascend)
        assertEquals(3, h.state.occupied)
        assertEquals(AtriumMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `判据3 下楼人数减一落地为零`() {
        val h = fresh()
        h.dispatch(AtriumEvent.Ascend)
        h.dispatch(AtriumEvent.Ascend)
        h.dispatch(AtriumEvent.Descend)
        assertEquals(1, h.state.occupied)
        h.dispatch(AtriumEvent.Descend)
        assertEquals(0, h.state.occupied)
        assertEquals(AtriumStage.Ground, h.stage)
    }

    @Test
    fun `判据3 落地再下楼幂等不减`() {
        val h = fresh()
        h.dispatch(AtriumEvent.Descend)
        assertEquals(0, h.state.occupied)
        assertEquals(AtriumMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `判据4 在席达楼层上限入 Top`() {
        val h = fresh()
        h.dispatch(AtriumEvent.Ascend)
        h.dispatch(AtriumEvent.Ascend)
        h.dispatch(AtriumEvent.Ascend)
        assertEquals(AtriumStage.Top, h.stage)
        assertEquals(AtriumMark.TOP, h.lastMark)
        assertEquals(1, h.stats.topCount)
        assertTrue(h.state.occupied >= h.state.spec.floorLevels)
    }

    @Test
    fun `判据2 天窗小于零钳到零`() {
        val h = fresh()
        h.dispatch(AtriumEvent.SetSkylight(-0.4f))
        assertEquals(0f, h.state.daylight, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `判据2 天窗大于一钳到一`() {
        val h = fresh()
        h.dispatch(AtriumEvent.SetSkylight(1.35f))
        assertEquals(1f, h.state.daylight, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `判据5 连续同开度幂等`() {
        val h = fresh()
        h.dispatch(AtriumEvent.SetSkylight(0.7f))
        h.dispatch(AtriumEvent.SetSkylight(0.7f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(AtriumMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `判据6 状态路径覆盖 Ground Ascending Top Sealed`() {
        val h = fresh()
        assertEquals(AtriumStage.Ground, h.stage)
        h.dispatch(AtriumEvent.Ascend)
        assertEquals(AtriumStage.Ascending, h.stage)
        h.dispatch(AtriumEvent.Ascend)
        h.dispatch(AtriumEvent.Ascend)
        assertEquals(AtriumStage.Top, h.stage)
        h.dispatch(AtriumEvent.Reset)
        assertEquals(AtriumStage.Sealed, h.stage)
    }

    @Test
    fun `非有限天窗进 INVALID 且状态不变`() {
        val h = fresh()
        val before = h.state.daylight
        h.dispatch(AtriumEvent.SetSkylight(Float.POSITIVE_INFINITY))
        assertEquals(AtriumMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(before, h.state.daylight, 1e-6f)
    }

    @Test
    fun `Reset 回种子日照且在席归零`() {
        val h = fresh()
        h.dispatch(AtriumEvent.Ascend)
        h.dispatch(AtriumEvent.SetSkylight(0.9f))
        h.dispatch(AtriumEvent.Reset)
        assertEquals(0, h.state.occupied)
        assertEquals(0.5f, h.state.daylight, 1e-6f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `日照量钳在零与一之间`() {
        val h = fresh()
        h.dispatch(AtriumEvent.SetSkylight(-2f))
        assertTrue(h.state.daylight >= 0f)
        h.dispatch(AtriumEvent.SetSkylight(2f))
        assertTrue(h.state.daylight <= 1f)
    }

    @Test
    fun `统计快照计数且空基线为零`() {
        val h = fresh()
        h.dispatch(AtriumEvent.SetSkylight(-0.2f))
        h.dispatch(AtriumEvent.SetSkylight(-0.2f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        assertTrue(Readingatrium2Stats.Empty.snapshot().values.all { it == 0 })
        val merged = Readingatrium2Stats.Empty.merge(h.stats)
        assertEquals(h.stats.eventTotal, merged.eventTotal)
    }

    @Test
    fun `top descend returns to ascending`() {
        val h = fresh()
        repeat(3) { h.dispatch(AtriumEvent.Ascend) }
        assertEquals(AtriumStage.Top, h.stage)
        h.dispatch(AtriumEvent.Descend)
        assertEquals(2, h.state.occupied)
        assertEquals(AtriumStage.Ascending, h.stage)
    }

    @Test
    fun `event total accumulates across events`() {
        val h = fresh()
        h.dispatch(AtriumEvent.Ascend)
        h.dispatch(AtriumEvent.Descend)
        h.dispatch(AtriumEvent.SetSkylight(0.7f))
        assertEquals(3, h.stats.eventTotal)
    }
}
