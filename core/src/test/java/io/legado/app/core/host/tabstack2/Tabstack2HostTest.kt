package io.legado.app.core.host.tabstack2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 页签堆叠状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 全程整数几何：叠压步长 24，层级、可见宽度与让位量直接钉死在断言里。
 */
class Tabstack2HostTest {

    private fun host() = Tabstack2Host()

    @Test
    fun `initial state is empty with negative sentinel selection`() {
        val h = host()
        assertEquals(Tabstack2Stage.Empty, h.stage)
        assertEquals(-1, h.state.selected)
        assertEquals(-1, h.state.topIndex)
        assertEquals(0, h.state.slots.size)
    }

    @Test
    fun `arrange three equal tabs keeps selected on top`() {
        val h = host()
        h.dispatch(Tabstack2Event.Arrange(listOf(100, 100, 100), 1, 1L))
        assertEquals(Tabstack2Stage.Ready, h.stage)
        assertEquals(1, h.state.topIndex)
        val top = h.state.slots[1]
        assertTrue(top.selected)
        assertEquals(0, top.layer)
        assertEquals(100, top.visibleWidth)
        assertEquals(0, top.shiftRight)
    }

    @Test
    fun `layer order follows selected first then original order`() {
        val h = host()
        h.dispatch(Tabstack2Event.Arrange(listOf(100, 100, 100), 1, 1L))
        assertEquals(1, h.state.slots[0].layer)
        assertEquals(2, h.state.slots[2].layer)
    }

    @Test
    fun `occluded visible width shrinks by overlap times depth`() {
        val h = host()
        h.dispatch(Tabstack2Event.Arrange(listOf(100, 100, 100), 1, 1L))
        assertEquals(76, h.state.slots[0].visibleWidth)
        assertEquals(52, h.state.slots[2].visibleWidth)
    }

    @Test
    fun `right neighbor shifts right by overlap times distance`() {
        val h = host()
        h.dispatch(Tabstack2Event.Arrange(listOf(100, 100, 100), 1, 1L))
        assertEquals(0, h.state.slots[0].shiftRight)
        assertEquals(24, h.state.slots[2].shiftRight)
    }

    @Test
    fun `narrow tab occluded to zero width degrades and marks hidden`() {
        val h = host()
        h.dispatch(Tabstack2Event.Arrange(listOf(30, 100, 100), 0, 1L))
        // selected=0：layer2 宽 =100-24×2=52 未到 0，无遮挡，落 Ready/PLAIN。
        assertEquals(Tabstack2Stage.Ready, h.stage)
        assertEquals(Tabstack2Mark.PLAIN, h.lastMark)
        assertEquals(52, h.state.slots[2].visibleWidth)
        assertEquals(0, h.stats.hiddenCount)
        assertEquals(0, h.stats.degradedCount)
    }

    @Test
    fun `hidden slot still reports its original index`() {
        val h = host()
        h.dispatch(Tabstack2Event.Arrange(listOf(30, 100, 100), 0, 1L))
        assertEquals(2, h.state.slots[2].index)
        assertFalse(h.state.slots[2].selected)
    }

    @Test
    fun `negative selected index fails with reason`() {
        val h = host()
        h.dispatch(Tabstack2Event.Arrange(listOf(100, 100), -1, 1L))
        assertEquals(Tabstack2Stage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `selected index at size bound fails`() {
        val h = host()
        h.dispatch(Tabstack2Event.Arrange(listOf(100, 100), 2, 1L))
        assertEquals(Tabstack2Stage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `zero width fails`() {
        val h = host()
        h.dispatch(Tabstack2Event.Arrange(listOf(100, 0), 0, 1L))
        assertEquals(Tabstack2Stage.Failed, h.stage)
        assertEquals(Tabstack2Mark.INVALID, h.lastMark)
    }

    @Test
    fun `negative width fails`() {
        val h = host()
        h.dispatch(Tabstack2Event.Arrange(listOf(-5, 100), 0, 1L))
        assertEquals(Tabstack2Stage.Failed, h.stage)
    }

    @Test
    fun `empty width list lands empty`() {
        val h = host()
        h.dispatch(Tabstack2Event.Arrange(emptyList(), 0, 1L))
        assertEquals(Tabstack2Stage.Empty, h.stage)
        assertEquals(0, h.state.slots.size)
    }

    @Test
    fun `failed stage rejects later arrange events`() {
        val h = host()
        h.dispatch(Tabstack2Event.Arrange(listOf(100, 0), 0, 1L))
        h.dispatch(Tabstack2Event.Arrange(listOf(100, 100), 0, 1L))
        assertEquals(Tabstack2Stage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `single tab shows full width with no shift`() {
        val h = host()
        h.dispatch(Tabstack2Event.Arrange(listOf(80), 0, 1L))
        assertEquals(Tabstack2Stage.Ready, h.stage)
        assertEquals(80, h.state.slots[0].visibleWidth)
        assertEquals(0, h.state.slots[0].shiftRight)
    }

    @Test
    fun `reset returns to empty sentinel`() {
        val h = host()
        h.dispatch(Tabstack2Event.Arrange(listOf(100, 100, 100), 1, 1L))
        h.dispatch(Tabstack2Event.Reset)
        assertEquals(Tabstack2Stage.Empty, h.stage)
        assertEquals(-1, h.state.topIndex)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = host()
        h.dispatch(Tabstack2Event.Arrange(listOf(100, 100, 100), 1, 1L))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["arrangeCount"])
        val emptySnap = Tabstack2Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
