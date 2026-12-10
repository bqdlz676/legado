package io.legado.app.core.host.woodblank

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 空态兜底单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 口径：空态优先级 零宽 → 字高非法 → 零年轮；合法后宽不足一字之高记偏窄。
 */
class WoodblankHostTest {

    private fun host() = WoodblankHost()

    @Test
    fun `initial face is empty placeholder`() {
        val h = host()
        assertEquals("", h.state.copyKey)
        assertEquals(WoodblankStage.Empty, h.stage)
        assertEquals(WoodblankMark.PLAIN, h.lastMark)
    }

    @Test
    fun `valid inputs yield assessable face`() {
        val h = host()
        h.assess(width = 120, charHeight = 30, rings = 5, nowMs = 0L)
        assertEquals("woodblank.assessable", h.state.copyKey)
        assertEquals("按牌面基线排版", h.state.suggestion)
        assertEquals(1, h.stats.finishedCount)
        assertEquals(WoodblankStage.Ready, h.stage)
    }

    @Test
    fun `zero width lands empty state`() {
        val h = host()
        h.assess(width = 0, charHeight = 30, rings = 5, nowMs = 0L)
        assertEquals("woodblank.width_zero", h.state.copyKey)
        assertEquals("加宽牌身至可容一字", h.state.suggestion)
        assertEquals(1, h.stats.placeholderCount)
        assertEquals(WoodblankStage.Empty, h.stage)
    }

    @Test
    fun `illegal zero height lands empty state`() {
        val h = host()
        h.assess(width = 120, charHeight = 0, rings = 5, nowMs = 0L)
        assertEquals("woodblank.height_illegal", h.state.copyKey)
        assertEquals("校正字高为正整数", h.state.suggestion)
        assertEquals(WoodblankMark.EMPTY, h.lastMark)
        assertEquals(WoodblankStage.Empty, h.stage)
    }

    @Test
    fun `zero rings lands empty state`() {
        val h = host()
        h.assess(width = 120, charHeight = 30, rings = 0, nowMs = 0L)
        assertEquals("woodblank.rings_zero", h.state.copyKey)
        assertEquals("补一年轮基线再估纹理", h.state.suggestion)
        assertEquals("rings-zero", h.lastHint)
        assertEquals(WoodblankStage.Empty, h.stage)
    }

    @Test
    fun `narrow board degrades`() {
        val h = host()
        h.assess(width = 10, charHeight = 30, rings = 5, nowMs = 0L)
        assertEquals("woodblank.narrow", h.state.copyKey)
        assertEquals("加宽牌身或缩小字号", h.state.suggestion)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(WoodblankStage.Degraded, h.stage)
    }

    @Test
    fun `negative width fails invalid`() {
        val h = host()
        h.assess(width = -1, charHeight = 30, rings = 5, nowMs = 0L)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(WoodblankMark.INVALID, h.lastMark)
        assertEquals("negative-width", h.lastHint)
        assertEquals(WoodblankStage.Failed, h.stage)
    }

    @Test
    fun `negative height fails invalid`() {
        val h = host()
        h.assess(width = 120, charHeight = -1, rings = 5, nowMs = 0L)
        assertEquals(WoodblankMark.INVALID, h.lastMark)
        assertEquals("negative-height", h.lastHint)
        assertEquals(WoodblankStage.Failed, h.stage)
    }

    @Test
    fun `negative rings fails invalid`() {
        val h = host()
        h.assess(width = 120, charHeight = 30, rings = -1, nowMs = 0L)
        assertEquals(WoodblankMark.INVALID, h.lastMark)
        assertEquals("negative-rings", h.lastHint)
        assertEquals(WoodblankStage.Failed, h.stage)
    }

    @Test
    fun `negative time fails invalid`() {
        val h = host()
        h.assess(width = 120, charHeight = 30, rings = 5, nowMs = -1L)
        assertEquals(WoodblankMark.INVALID, h.lastMark)
        assertEquals("negative-time", h.lastHint)
        assertEquals(WoodblankStage.Failed, h.stage)
    }

    @Test
    fun `width zero wins over other empty flags`() {
        val h = host()
        h.assess(width = 0, charHeight = 0, rings = 0, nowMs = 0L)
        assertEquals("woodblank.width_zero", h.state.copyKey)
        assertEquals(WoodblankStage.Empty, h.stage)
    }

    @Test
    fun `height illegal wins over rings zero`() {
        val h = host()
        h.assess(width = 120, charHeight = 0, rings = 0, nowMs = 0L)
        assertEquals("woodblank.height_illegal", h.state.copyKey)
        assertEquals(WoodblankStage.Empty, h.stage)
    }

    @Test
    fun `assess event through dispatch`() {
        val h = host()
        h.dispatch(WoodblankEvent.Assess(width = 120, charHeight = 30, rings = 5, nowMs = 12L))
        assertEquals("woodblank.assessable", h.state.copyKey)
        assertEquals(1, h.stats.eventTotal)
        assertEquals(WoodblankStage.Ready, h.stage)
    }

    @Test
    fun `reset returns to empty placeholder`() {
        val h = host()
        h.assess(width = 120, charHeight = 30, rings = 5, nowMs = 0L)
        h.dispatch(WoodblankEvent.Reset)
        assertEquals("", h.state.copyKey)
        assertEquals(WoodblankStage.Empty, h.stage)
        // onReset 仅复位面孔/阶段，累计统计留存不清零；就绪路径 finishedCount=1（Host.kt:111,156）。
        assertEquals(1, h.stats.finishedCount)
    }

    @Test
    fun `stats snapshot carries concrete counters`() {
        val h = host()
        // eventTotal 仅在 dispatch 内 +1（Host.kt:42）；走公开 assess 绕过 dispatch 不计 eventTotal，故改走 Assess 事件。
        h.dispatch(WoodblankEvent.Assess(width = 120, charHeight = 30, rings = 5, nowMs = 0L))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["finishedCount"])
        assertEquals(0, snap["rejectedCount"])
        assertEquals(0, snap["invalidCount"])
    }

    @Test
    fun `ready suggestion matches baseline copy`() {
        val h = host()
        h.assess(width = 60, charHeight = 30, rings = 3, nowMs = 0L)
        assertEquals("woodblank.assessable", h.state.copyKey)
        assertEquals("按牌面基线排版", h.state.suggestion)
        assertEquals(WoodblankMark.READY, h.lastMark)
    }
}
