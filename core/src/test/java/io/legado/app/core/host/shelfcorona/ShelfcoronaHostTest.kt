package io.legado.app.core.host.shelfcorona

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

/**
 * 檐冠线脚状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfcoronaHostTest {

    private fun fresh() = ShelfcoronaHost(CoronaSpec(crownHeight = 0.5f, dentilCount = 8))

    @Test
    fun `fresh host starts flat with seed silhouette`() {
        val h = fresh()
        assertEquals(CoronaStage.Flat, h.stage)
        assertEquals(0.5f, h.state.spec.crownHeight, 1e-4f)
        assertEquals(8, h.state.spec.dentilCount)
        assertEquals(0.5f * 0.75f + 8 * 0.012f, h.state.silhouette, 1e-4f)
    }

    @Test
    fun `crown below zero clamps to zero`() {
        val h = fresh()
        h.dispatch(ShelfcoronaEvent.SetCrown(-0.25f))
        assertEquals(0f, h.state.spec.crownHeight, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `crown above one clamps to one`() {
        val h = fresh()
        h.dispatch(ShelfcoronaEvent.SetCrown(1.4f))
        assertEquals(1f, h.state.spec.crownHeight, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `dentils below zero clamps to zero`() {
        val h = fresh()
        h.dispatch(ShelfcoronaEvent.SetDentils(-3))
        assertEquals(0, h.state.spec.dentilCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `dentils above twenty clamps to twenty`() {
        val h = fresh()
        h.dispatch(ShelfcoronaEvent.SetDentils(32))
        assertEquals(20, h.state.spec.dentilCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `silhouette follows crown and dentils formula`() {
        val h = fresh()
        h.dispatch(ShelfcoronaEvent.SetCrown(0.8f))
        h.dispatch(ShelfcoronaEvent.SetDentils(10))
        // 0.8×0.75 + 10×0.012 = 0.6 + 0.12 = 0.72
        assertEquals(0.72f, h.state.silhouette, 1e-4f)
    }

    @Test
    fun `silhouette stays within zero and one at extremes`() {
        val h = fresh()
        h.dispatch(ShelfcoronaEvent.SetCrown(1f))
        h.dispatch(ShelfcoronaEvent.SetDentils(20))
        // 0.75 + 0.24 = 0.99，公式天然不到 1；断言不越上界、不低于下界。
        assertTrue(h.state.silhouette <= 1f)
        assertTrue(h.state.silhouette >= 0f)
        assertEquals(0.99f, h.state.silhouette, 1e-4f)
    }

    @Test
    fun `rise above crown gate lands crowned`() {
        val h = fresh()
        h.dispatch(ShelfcoronaEvent.SetCrown(0.8f))
        h.dispatch(ShelfcoronaEvent.SetDentils(9))
        h.dispatch(ShelfcoronaEvent.Rise)
        assertEquals(CoronaStage.Crowned, h.stage)
        assertEquals(CoronaMark.CROWNED, h.lastMark)
        assertEquals(1, h.stats.crownedCount)
    }

    @Test
    fun `rise below crown gate stays rising`() {
        val h = fresh()
        h.dispatch(ShelfcoronaEvent.SetCrown(0.8f))
        h.dispatch(ShelfcoronaEvent.SetDentils(8))
        h.dispatch(ShelfcoronaEvent.Rise)
        assertEquals(CoronaStage.Rising, h.stage)
        assertFalse(h.state.silhouette > 0.7f)
    }

    @Test
    fun `repeating same crown and dentils is idempotent`() {
        val h = fresh()
        h.dispatch(ShelfcoronaEvent.SetCrown(0.4f))
        h.dispatch(ShelfcoronaEvent.SetDentils(5))
        h.dispatch(ShelfcoronaEvent.SetCrown(0.4f))
        h.dispatch(ShelfcoronaEvent.SetDentils(5))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(CoronaMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `repeating rise is idempotent`() {
        val h = fresh()
        h.dispatch(ShelfcoronaEvent.SetCrown(0.8f))
        h.dispatch(ShelfcoronaEvent.SetDentils(9))
        h.dispatch(ShelfcoronaEvent.Rise)
        h.dispatch(ShelfcoronaEvent.Rise)
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(CoronaMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `stage path covers flat rising crowned reset`() {
        val h = fresh()
        assertEquals(CoronaStage.Flat, h.stage)
        h.dispatch(ShelfcoronaEvent.SetCrown(0.8f))
        assertEquals(CoronaStage.Rising, h.stage)
        h.dispatch(ShelfcoronaEvent.SetDentils(9))
        h.dispatch(ShelfcoronaEvent.Rise)
        assertEquals(CoronaStage.Crowned, h.stage)
        h.dispatch(ShelfcoronaEvent.Reset)
        assertEquals(CoronaStage.Reset, h.stage)
    }

    @Test
    fun `non finite crown is invalid and leaves state unchanged`() {
        val h = fresh()
        val before = h.state.silhouette
        h.dispatch(ShelfcoronaEvent.SetCrown(Float.NaN))
        assertEquals(CoronaMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(before, h.state.silhouette, 1e-4f)
    }

    @Test
    fun `reset restores seed but keeps accumulated stats`() {
        val h = fresh()
        h.dispatch(ShelfcoronaEvent.SetCrown(0.9f))
        h.dispatch(ShelfcoronaEvent.SetDentils(12))
        h.dispatch(ShelfcoronaEvent.Reset)
        assertEquals(0.5f, h.state.spec.crownHeight, 1e-4f)
        assertEquals(8, h.state.spec.dentilCount)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot maps counters and empty baseline all zero`() {
        val h = fresh()
        h.dispatch(ShelfcoronaEvent.SetCrown(-0.2f))
        h.dispatch(ShelfcoronaEvent.SetCrown(-0.2f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        assertTrue(ShelfcoronaStats.Empty.snapshot().values.all { it == 0 })
        val merged = ShelfcoronaStats.Empty.merge(h.stats)
        assertEquals(h.stats.eventTotal, merged.eventTotal)
    }

    // 主路径：齿饰个数等于下限 0 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `dentils equal lower bound clamps neither`() {
        val h = fresh()
        h.dispatch(ShelfcoronaEvent.SetDentils(0))
        assertEquals(0, h.state.spec.dentilCount)
        assertEquals(CoronaMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：冠高等于上限 1 不钳制，不计 clamped。
    @Test
    fun `crown equal upper bound clamps neither`() {
        val h = fresh()
        h.dispatch(ShelfcoronaEvent.SetCrown(1f))
        assertEquals(1f, h.state.spec.crownHeight, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
