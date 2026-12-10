package io.legado.app.core.host.scribblecolor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 笔色纸色单测：逐条对照派单判据，断言均为具体值——改坏亮度、对比与描边色口径即变红。
 */
class ScribblecolorHostTest {

    private fun host() = ScribblecolorHost()

    private fun pack(a: Int, r: Int, g: Int, b: Int): Int =
        (a shl 24) or (r shl 16) or (g shl 8) or b

    @Test
    fun `black on white high contrast ready`() {
        val h = host()
        val r = h.inspect(pack(0xFF, 0x00, 0x00, 0x00), pack(0xFF, 0xFF, 0xFF, 0xFF), 1000L)
        assertFalse(r.report.needsOutline)
        assertEquals(Tone.DARK, r.report.penTone)
        assertEquals(Tone.LIGHT, r.report.paperTone)
        assertEquals(1000, r.report.contrastApprox)
        assertEquals(ColorStage.Ready, h.stage())
    }

    @Test
    fun `white on white low contrast needs outline`() {
        val h = host()
        val white = pack(0xFF, 0xFF, 0xFF, 0xFF)
        val r = h.inspect(white, white, 1000L)
        assertTrue(r.report.needsOutline)
        assertEquals(ColorMark.LOW_CONTRAST, r.mark)
        assertEquals(ColorStage.Degraded, h.stage())
    }

    @Test
    fun `black on black needs light outline`() {
        val h = host()
        val black = pack(0xFF, 0x00, 0x00, 0x00)
        val r = h.inspect(black, black, 1000L)
        assertTrue(r.report.needsOutline)
        assertEquals(pack(0xFF, 0xFF, 0xFF, 0xFF), r.report.outlineArgb)
    }

    @Test
    fun `light paper outline dark packed`() {
        val h = host()
        val r = h.inspect(pack(0xFF, 0x00, 0x00, 0x00), pack(0xFF, 0xFF, 0xFF, 0xFF), 1000L)
        assertEquals(pack(0xFF, 0x1A, 0x1A, 0x1A), r.report.outlineArgb)
    }

    @Test
    fun `dark paper outline white packed`() {
        val h = host()
        val black = pack(0xFF, 0x00, 0x00, 0x00)
        val r = h.inspect(pack(0xFF, 0xFF, 0xFF, 0xFF), black, 1000L)
        assertEquals(pack(0xFF, 0xFF, 0xFF, 0xFF), r.report.outlineArgb)
    }

    @Test
    fun `neutral paper outline mid gray`() {
        val h = host()
        val neutral = pack(0xFF, 0x80, 0x80, 0x80)
        val r = h.inspect(pack(0xFF, 0x00, 0x00, 0x00), neutral, 1000L)
        assertEquals(Tone.NEUTRAL, r.report.paperTone)
        assertEquals(pack(0xFF, 0x33, 0x33, 0x33), r.report.outlineArgb)
    }

    @Test
    fun `contrast approx black white is one thousand`() {
        val h = host()
        val r = h.inspect(pack(0xFF, 0x00, 0x00, 0x00), pack(0xFF, 0xFF, 0xFF, 0xFF), 1000L)
        assertEquals(1000, r.report.contrastApprox)
    }

    @Test
    fun `negative nowMs fails`() {
        val h = host()
        val r = h.inspect(pack(0xFF, 0x00, 0x00, 0x00), pack(0xFF, 0xFF, 0xFF, 0xFF), -1L)
        assertEquals(ColorMark.INVALID, r.mark)
        assertTrue(r.reason.isNotEmpty())
        assertEquals(ColorStage.Failed, h.stage())
    }

    @Test
    fun `transparent pen fails`() {
        val h = host()
        val r = h.inspect(0x00FFFFFF, pack(0xFF, 0xFF, 0xFF, 0xFF), 1000L)
        assertEquals(ColorMark.INVALID, r.mark)
        assertTrue(r.reason.isNotEmpty())
    }

    @Test
    fun `transparent paper fails`() {
        val h = host()
        val r = h.inspect(pack(0xFF, 0x00, 0x00, 0x00), 0x00000000, 1000L)
        assertEquals(ColorMark.INVALID, r.mark)
        assertTrue(r.reason.isNotEmpty())
    }

    @Test
    fun `gray on gray low contrast lands degraded`() {
        val h = host()
        val gray = pack(0xFF, 0x80, 0x80, 0x80)
        val r = h.inspect(gray, gray, 1000L)
        assertTrue(r.report.needsOutline)
        assertEquals(0, r.report.contrastApprox)
        assertEquals(ColorStage.Degraded, h.stage())
    }

    @Test
    fun `stats record ready degraded invalid outline light dark`() {
        val h = host()
        h.inspect(pack(0xFF, 0x00, 0x00, 0x00), pack(0xFF, 0xFF, 0xFF, 0xFF), 1000L)
        h.inspect(pack(0xFF, 0xFF, 0xFF, 0xFF), pack(0xFF, 0xFF, 0xFF, 0xFF), 1000L)
        h.inspect(0x00FFFFFF, pack(0xFF, 0xFF, 0xFF, 0xFF), 1000L)
        val snap = h.stats().snapshot()
        // snapshot 计数字段为 Long，期望值用 Long 字面量比较，值不变。
        assertEquals(3L, snap["inspects"])
        assertEquals(1L, snap["ready"])
        assertEquals(1L, snap["degraded"])
        assertEquals(1L, snap["invalid"])
        assertEquals(1L, snap["outlineNeeded"])
        assertEquals(1L, snap["penLight"])
        assertEquals(1L, snap["penDark"])
    }

    @Test
    fun `reset returns empty stage`() {
        val h = host()
        h.inspect(pack(0xFF, 0x00, 0x00, 0x00), pack(0xFF, 0xFF, 0xFF, 0xFF), 1000L)
        h.accept(ColorEvent.Reset)
        assertEquals(ColorStage.Empty, h.stage())
        assertEquals(0, h.state().report.contrastApprox)
    }
}
