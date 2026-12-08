package io.legado.app.core.host.tabbar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D25 底栏几何单测：中心 x、命中区间 [start,end)、建议高度夹紧逐条钉死具体值。
 * 整数几何：槽位均布、余数并入末槽、末槽右界贴齐布宽右界；非法入参落 Failed 不夹紧。
 */
class TabbarHostTest {

    private fun host() = TabbarHost()

    @Test
    fun `initial state is empty sentinel with no slots`() {
        val h = host()
        assertEquals(TabbarStage.Empty, h.stage)
        assertTrue(h.state.slots.isEmpty())
        assertEquals(0, h.state.heightSuggest)
    }

    @Test
    fun `plain three sixty width divides three equal slots`() {
        val h = host()
        h.dispatch(TabbarEvent.Inspect(360, 0, 0, 3, 52, 1L))
        assertEquals(TabbarStage.Ready, h.stage)
        assertEquals(3, h.state.slots.size)
        assertEquals(0, h.state.slots[0].startX)
        assertEquals(120, h.state.slots[0].endX)
        assertEquals(60, h.state.slots[0].centerX)
        assertEquals(120, h.state.slots[1].startX)
        assertEquals(240, h.state.slots[1].endX)
        assertEquals(180, h.state.slots[1].centerX)
        assertEquals(240, h.state.slots[2].startX)
        assertEquals(360, h.state.slots[2].endX)
        assertEquals(300, h.state.slots[2].centerX)
    }

    @Test
    fun `safe area insets shrink available width`() {
        val h = host()
        h.dispatch(TabbarEvent.Inspect(360, 16, 16, 3, 52, 1L))
        assertEquals(16, h.state.slots[0].startX)
        assertEquals(125, h.state.slots[0].endX)
        assertEquals(70, h.state.slots[0].centerX)
        assertEquals(125, h.state.slots[1].startX)
        assertEquals(234, h.state.slots[1].endX)
        assertEquals(179, h.state.slots[1].centerX)
        assertEquals(234, h.state.slots[2].startX)
        assertEquals(344, h.state.slots[2].endX)
        assertEquals(289, h.state.slots[2].centerX)
    }

    @Test
    fun `height below minimum clamps to forty eight`() {
        val h = host()
        h.dispatch(TabbarEvent.Inspect(360, 0, 0, 3, 30, 1L))
        assertEquals(48, h.state.heightSuggest)
    }

    @Test
    fun `height above maximum clamps to fifty six`() {
        val h = host()
        h.dispatch(TabbarEvent.Inspect(360, 0, 0, 3, 80, 1L))
        assertEquals(56, h.state.heightSuggest)
    }

    @Test
    fun `height inside range keeps raw value`() {
        val h = host()
        h.dispatch(TabbarEvent.Inspect(360, 0, 0, 3, 52, 1L))
        assertEquals(52, h.state.heightSuggest)
    }

    @Test
    fun `lower boundary forty eight stays`() {
        val h = host()
        h.dispatch(TabbarEvent.Inspect(360, 0, 0, 3, 48, 1L))
        assertEquals(48, h.state.heightSuggest)
    }

    @Test
    fun `upper boundary fifty six stays`() {
        val h = host()
        h.dispatch(TabbarEvent.Inspect(360, 0, 0, 3, 56, 1L))
        assertEquals(56, h.state.heightSuggest)
    }

    @Test
    fun `negative width fails`() {
        val h = host()
        h.dispatch(TabbarEvent.Inspect(-1, 0, 0, 3, 52, 1L))
        assertEquals(TabbarStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `negative inset fails`() {
        val h = host()
        h.dispatch(TabbarEvent.Inspect(360, -4, 0, 3, 52, 1L))
        assertEquals(TabbarStage.Failed, h.stage)
    }

    @Test
    fun `insets sum beyond width fails`() {
        val h = host()
        h.dispatch(TabbarEvent.Inspect(30, 16, 16, 3, 52, 1L))
        assertEquals(TabbarStage.Failed, h.stage)
    }

    @Test
    fun `count two fails because d twenty five fixes three tabs`() {
        val h = host()
        h.dispatch(TabbarEvent.Inspect(360, 0, 0, 2, 52, 1L))
        assertEquals(TabbarStage.Failed, h.stage)
    }

    @Test
    fun `count four fails`() {
        val h = host()
        h.dispatch(TabbarEvent.Inspect(360, 0, 0, 4, 52, 1L))
        assertEquals(TabbarStage.Failed, h.stage)
    }

    @Test
    fun `count zero fails`() {
        val h = host()
        h.dispatch(TabbarEvent.Inspect(360, 0, 0, 0, 52, 1L))
        assertEquals(TabbarStage.Failed, h.stage)
    }

    @Test
    fun `zero available after insets fails`() {
        val h = host()
        h.dispatch(TabbarEvent.Inspect(32, 16, 16, 3, 52, 1L))
        assertEquals(TabbarStage.Failed, h.stage)
    }

    @Test
    fun `negative preferred height fails`() {
        val h = host()
        h.dispatch(TabbarEvent.Inspect(360, 0, 0, 3, -1, 1L))
        assertEquals(TabbarStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `last slot right edge touches available right edge`() {
        val h = host()
        h.dispatch(TabbarEvent.Inspect(331, 10, 7, 3, 52, 1L))
        assertEquals(10 + 331 - 10 - 7, h.state.slots.last().endX)
    }

    @Test
    fun `slot centers are strictly increasing`() {
        val h = host()
        h.dispatch(TabbarEvent.Inspect(360, 8, 8, 3, 52, 1L))
        val centers = h.state.slots.map { it.centerX }
        assertTrue(centers[0] < centers[1])
        assertTrue(centers[1] < centers[2])
    }

    @Test
    fun `reset returns to empty sentinel`() {
        val h = host()
        h.dispatch(TabbarEvent.Inspect(360, 0, 0, 3, 52, 1L))
        h.dispatch(TabbarEvent.Reset)
        assertEquals(TabbarStage.Empty, h.stage)
        assertTrue(h.state.slots.isEmpty())
    }

    @Test
    fun `stats tally ready and invalid with snapshot`() {
        val h = host()
        h.dispatch(TabbarEvent.Inspect(360, 0, 0, 3, 52, 1L))
        h.dispatch(TabbarEvent.Inspect(360, 0, 0, 2, 52, 1L))
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
        assertEquals(1, h.stats.invalidCount)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["readyCount"])
        assertTrue(TabbarStats.Empty.snapshot().values.all { it == 0 })
    }
}
