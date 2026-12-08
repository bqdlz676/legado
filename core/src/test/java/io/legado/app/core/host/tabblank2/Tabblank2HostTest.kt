package io.legado.app.core.host.tabblank2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D25 导航空态纯 JVM 单测：主路径（三 Tab 齐备 Ready）/ 边界（无 Tab Empty、Tab 数越界 Failed）/
 * 首启落点退化与统计复位三类齐，断言均为具体值。
 */
class Tabblank2HostTest {

    private fun host() = Tabblank2Host()

    private fun inspect(
        h: Tabblank2Host,
        count: Int,
        current: Int,
        firstLaunch: Boolean,
        nowMs: Long = 0L,
    ) {
        h.dispatch(Tabblank2Event.Inspect(count = count, current = current, firstLaunch = firstLaunch, nowMs = nowMs))
    }

    /** 主路径：三 Tab 齐备、落点 0、非首启 → Ready，tabsReady 置真，readyCount +1。 */
    @Test
    fun `ready when three tabs are present and landing normal`() {
        val h = host()
        inspect(h, count = 3, current = 0, firstLaunch = false)
        assertEquals(Tabblank2Stage.Ready, h.stage)
        assertEquals(Tabblank2Mark.READY, h.lastMark)
        assertTrue(h.state.tabsReady)
        assertEquals("", h.state.copyKey)
        assertEquals(1, h.stats.readyCount)
    }

    /** 边界：零 Tab → Empty 无 Tab 态，文案键 tab.blank2.none，noneCount +1。 */
    @Test
    fun `zero tabs falls into none empty state`() {
        val h = host()
        inspect(h, count = 0, current = 0, firstLaunch = false)
        assertEquals(Tabblank2Stage.Empty, h.stage)
        assertEquals(Tabblank2Mark.NONE, h.lastMark)
        assertEquals("tab.blank2.none", h.state.copyKey)
        assertEquals(1, h.stats.noneCount)
    }

    /** 边界：Tab 数超过三枚裁剪上限 → Failed，invalidCount +1，原因留痕非空。 */
    @Test
    fun `tab count above three fails`() {
        val h = host()
        inspect(h, count = 5, current = 0, firstLaunch = false)
        assertEquals(Tabblank2Stage.Failed, h.stage)
        assertEquals(Tabblank2Mark.INVALID, h.lastMark)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.invalidCount)
    }

    /** 首启未落书架（落点非 0）→ Degraded 首启失配，degradedCount +1。 */
    @Test
    fun `first launch landing off shelf is degraded`() {
        val h = host()
        inspect(h, count = 3, current = 1, firstLaunch = true)
        assertEquals(Tabblank2Stage.Degraded, h.stage)
        assertEquals(Tabblank2Mark.FIRST_LAUNCH_MISMATCH, h.lastMark)
        assertEquals("tab.blank2.firstlaunch.mismatch", h.state.copyKey)
        assertEquals(1, h.stats.degradedCount)
    }

    /** 统计累加与复位：两次事件 eventTotal=2；复位回 Empty 哨兵，累计统计不清零。 */
    @Test
    fun `reset returns to empty sentinel while stats retained`() {
        val h = host()
        inspect(h, count = 3, current = 0, firstLaunch = false)
        h.dispatch(Tabblank2Event.Reset)
        assertEquals(Tabblank2Stage.Empty, h.stage)
        assertEquals(Tabblank2Mark.INVALID, h.lastMark)
        assertEquals(0, h.state.count)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }
}
