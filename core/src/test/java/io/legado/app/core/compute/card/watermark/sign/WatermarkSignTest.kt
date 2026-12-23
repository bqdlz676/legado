package io.legado.app.core.compute.card.watermark.sign

import io.legado.app.core.compute.card.watermark.mark.WatermarkKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * sign 子包单测：署名两段回落与默认文案、署名条落位、遮挡处置两档、计算留痕快照。
 * 纯 JVM，只用 org.junit，不引 kotlin.test。
 */
class WatermarkSignTest {

    @Test
    fun `compose joins author and source with separator`() {
        // 红点：两段拼装漏分隔符，或分段字段错位，本断言红。
        val text = SignatureTexts.compose("苏轼", "《东坡志林》")
        assertEquals("苏轼 · 《东坡志林》", text.text)
        assertEquals("苏轼", text.authorPart)
        assertEquals("《东坡志林》", text.sourcePart)
        assertFalse(text.fallbackUsed)
    }

    @Test
    fun `compose falls back to whichever single segment exists`() {
        val authorOnly = SignatureTexts.compose("杜甫", null)
        assertEquals("杜甫", authorOnly.text)
        assertEquals("杜甫", authorOnly.authorPart)
        assertEquals("", authorOnly.sourcePart)

        val sourceOnly = SignatureTexts.compose(null, "《诗经·小雅》")
        assertEquals("《诗经·小雅》", sourceOnly.text)
        assertEquals("《诗经·小雅》", sourceOnly.sourcePart)
    }

    @Test
    fun `compose gives non-empty default when both segments missing`() {
        // 红点：全缺落出空串，或未标记回落，本断言红。
        val nullBoth = SignatureTexts.compose(null, null)
        assertTrue(nullBoth.text.isNotEmpty())
        assertEquals(SignatureTexts.DEFAULT_SIGNATURE, nullBoth.text)
        assertTrue(nullBoth.fallbackUsed)

        val blankBoth = SignatureTexts.compose("   ", "")
        assertTrue(blankBoth.fallbackUsed)
        assertEquals(SignatureTexts.DEFAULT_SIGNATURE, blankBoth.text)
    }

    @Test
    fun `center layout bands text with symmetric side margins`() {
        // 红点：居中偏移算偏，左右留白不对称，或条高未按字号档折算，本断言红。
        val band = SignatureLayouts.arrange(
            canvasWidthPx = 300,
            canvasHeightPx = 400,
            textWidthPx = 120,
            fontSizePx = 20,
            paddingPx = 24,
            align = SignatureAlign.CENTER,
        )
        assertEquals(30, band.height)
        assertEquals(252, band.width)
        assertEquals(90, band.x)
        assertEquals(346, band.y)
        assertEquals(band.leftMarginPx, band.rightMarginPx)
        assertEquals(24, band.leftMarginPx)
    }

    @Test
    fun `bottom right layout hugs right margin`() {
        val band = SignatureLayouts.arrange(
            canvasWidthPx = 300,
            canvasHeightPx = 400,
            textWidthPx = 120,
            fontSizePx = 20,
            paddingPx = 24,
            align = SignatureAlign.BOTTOM_RIGHT,
        )
        assertEquals(156, band.x)
        assertEquals(band.leftMarginPx, band.rightMarginPx)
        assertEquals(24, band.rightMarginPx)
    }

    @Test
    fun `guard passes band through when body line does not overlap`() {
        val band = SignatureLayouts.arrange(300, 400, 120, 20, 24, SignatureAlign.CENTER)
        val body = BodyLineBox(24, 300, 252, 26)
        val verdict = SignatureGuards.guard(body, band, 400)
        assertEquals(GuardState.OK, verdict.state)
        assertEquals(band.y, verdict.adjustedBand.y)
        assertFalse(verdict.needsTrimBody)
    }

    @Test
    fun `guard shifts signature down when overlapping body line`() {
        val band = SignatureLayouts.arrange(300, 400, 120, 20, 24, SignatureAlign.CENTER)
            .copy(y = 310)
        val body = BodyLineBox(24, 300, 252, 26)
        val verdict = SignatureGuards.guard(body, band, 400)
        assertEquals(GuardState.CONFLICT, verdict.state)
        assertEquals(GuardAction.SHIFT_SIGNATURE_DOWN, verdict.action)
        assertEquals(334, verdict.adjustedBand.y)
        assertFalse(verdict.needsTrimBody)
    }

    @Test
    fun `guard flags body trim when shift still leaves canvas`() {
        val band = SignatureLayouts.arrange(300, 400, 120, 20, 24, SignatureAlign.CENTER)
            .copy(y = 380)
        val body = BodyLineBox(24, 380, 252, 16)
        val verdict = SignatureGuards.guard(body, band, 400)
        assertEquals(GuardState.CONFLICT, verdict.state)
        assertTrue(verdict.needsTrimBody)
    }

    @Test
    fun `trace snapshot records kind cell counts and downgrade flag`() {
        val trace = WatermarkTrace.of(WatermarkKind.DiagonalTile, 35, 8, downgradeNeeded = true)
        assertEquals(WatermarkKind.DiagonalTile, trace.kind)
        assertEquals(35, trace.totalCells)
        assertEquals(8, trace.skippedCells)
        assertTrue(trace.downgradeNeeded)

        assertEquals(WatermarkKind.CornerStamp, WatermarkTrace.EMPTY.kind)
        assertEquals(0, WatermarkTrace.EMPTY.totalCells)
        assertEquals(0, WatermarkTrace.EMPTY.skippedCells)
        assertFalse(WatermarkTrace.EMPTY.downgradeNeeded)
    }
}
