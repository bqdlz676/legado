package io.legado.app.core.host.woodtag

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 牌面容量单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 口径：字格见方，单字宽 = 字高；容量 = 牌宽 整除 字高；一行容两字及以上才横排。
 */
class WoodtagHostTest {

    private fun host() = WoodtagHost()

    @Test
    fun `initial face is empty placeholder`() {
        val h = host()
        assertEquals(0, h.state.capacity)
        assertEquals(0, h.state.remainingWidth)
        assertFalse(h.state.horizontalRequired)
        assertEquals(WoodtagStage.Empty, h.stage)
        assertEquals(WoodtagMark.PLAIN, h.lastMark)
    }

    @Test
    fun `zero width lands empty placeholder`() {
        val h = host()
        h.tag(tagWidth = 0, charHeight = 30, nowMs = 0L)
        assertEquals(0, h.state.capacity)
        assertEquals(0, h.state.remainingWidth)
        assertEquals("woodtag.width_zero", h.state.copyKey)
        assertEquals(1, h.stats.placeholderCount)
        assertEquals(WoodtagStage.Empty, h.stage)
    }

    @Test
    fun `wide board fits four horizontally`() {
        val h = host()
        h.tag(tagWidth = 120, charHeight = 30, nowMs = 0L)
        assertEquals(4, h.state.capacity)
        assertEquals(0, h.state.remainingWidth)
        assertTrue(h.state.horizontalRequired)
        assertFalse(h.state.cramped)
        assertEquals(120, h.state.suggestedWidth)
        assertEquals(1, h.stats.finishedCount)
        assertEquals(WoodtagStage.Ready, h.stage)
    }

    @Test
    fun `partial remainder after division`() {
        val h = host()
        h.tag(tagWidth = 100, charHeight = 30, nowMs = 0L)
        assertEquals(3, h.state.capacity)
        assertEquals(10, h.state.remainingWidth)
        assertTrue(h.state.horizontalRequired)
        assertEquals("woodtag.fits_row", h.state.copyKey)
    }

    @Test
    fun `single glyph cramped degrades`() {
        val h = host()
        h.tag(tagWidth = 30, charHeight = 30, nowMs = 0L)
        assertEquals(1, h.state.capacity)
        assertEquals(0, h.state.remainingWidth)
        assertTrue(h.state.cramped)
        assertFalse(h.state.horizontalRequired)
        assertEquals("woodtag.single_glyph", h.state.copyKey)
        assertEquals(WoodtagMark.DEGRADED, h.lastMark)
        assertEquals(WoodtagStage.Degraded, h.stage)
    }

    @Test
    fun `too narrow cannot hold one glyph`() {
        val h = host()
        h.tag(tagWidth = 29, charHeight = 30, nowMs = 0L)
        assertEquals(0, h.state.capacity)
        assertEquals(29, h.state.remainingWidth)
        assertFalse(h.state.cramped)
        assertEquals("woodtag.too_narrow", h.state.copyKey)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `illegal zero height fails invalid`() {
        val h = host()
        h.tag(tagWidth = 120, charHeight = 0, nowMs = 0L)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(WoodtagMark.INVALID, h.lastMark)
        assertEquals("illegal-char-height", h.lastHint)
        assertEquals(WoodtagStage.Failed, h.stage)
    }

    @Test
    fun `illegal negative height fails invalid`() {
        val h = host()
        h.tag(tagWidth = 120, charHeight = -5, nowMs = 0L)
        assertEquals(WoodtagMark.INVALID, h.lastMark)
        assertEquals(WoodtagStage.Failed, h.stage)
        assertEquals("char height must be 1..200", h.reason)
    }

    @Test
    fun `height above max fails invalid`() {
        val h = host()
        h.tag(tagWidth = 120, charHeight = 201, nowMs = 0L)
        assertEquals(WoodtagMark.INVALID, h.lastMark)
        assertEquals("illegal-char-height", h.lastHint)
        assertEquals(WoodtagStage.Failed, h.stage)
    }

    @Test
    fun `negative width fails invalid`() {
        val h = host()
        h.tag(tagWidth = -1, charHeight = 30, nowMs = 0L)
        assertEquals(WoodtagMark.INVALID, h.lastMark)
        assertEquals("negative-width", h.lastHint)
        assertEquals(WoodtagStage.Failed, h.stage)
    }

    @Test
    fun `negative time fails invalid`() {
        val h = host()
        h.tag(tagWidth = 120, charHeight = 30, nowMs = -1L)
        assertEquals(WoodtagMark.INVALID, h.lastMark)
        assertEquals("negative-time", h.lastHint)
        assertEquals(WoodtagStage.Failed, h.stage)
    }

    @Test
    fun `suggested width scales with char height`() {
        val h = host()
        h.tag(tagWidth = 160, charHeight = 40, nowMs = 0L)
        assertEquals(4, h.state.capacity)
        assertEquals(160, h.state.suggestedWidth)
        assertEquals(0, h.state.remainingWidth)
    }

    @Test
    fun `two glyphs still require horizontal row`() {
        val h = host()
        h.tag(tagWidth = 60, charHeight = 30, nowMs = 0L)
        assertEquals(2, h.state.capacity)
        assertTrue(h.state.horizontalRequired)
        assertEquals(WoodtagStage.Ready, h.stage)
    }

    @Test
    fun `stats snapshot carries concrete counters`() {
        val h = host()
        // eventTotal 仅在 dispatch 内 +1（Host.kt:49）；走公开 tag 绕过 dispatch 不计 eventTotal，故改走 Tag 事件。
        h.dispatch(WoodtagEvent.Tag(tagWidth = 120, charHeight = 30, nowMs = 0L))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["finishedCount"])
        assertEquals(0, snap["rejectedCount"])
        assertEquals(0, snap["invalidCount"])
    }

    @Test
    fun `tag event through dispatch`() {
        val h = host()
        h.dispatch(WoodtagEvent.Tag(tagWidth = 100, charHeight = 30, nowMs = 12L))
        assertEquals(3, h.state.capacity)
        assertEquals(1, h.stats.eventTotal)
        assertEquals(WoodtagStage.Ready, h.stage)
    }

    @Test
    fun `reset returns to empty placeholder`() {
        val h = host()
        h.tag(tagWidth = 120, charHeight = 30, nowMs = 0L)
        h.dispatch(WoodtagEvent.Reset)
        assertEquals(0, h.state.capacity)
        assertEquals(WoodtagStage.Empty, h.stage)
        // onReset 仅复位面孔/阶段，累计统计留存不清零；就绪路径 finishedCount=1（Host.kt:114,141）。
        assertEquals(1, h.stats.finishedCount)
    }
}
