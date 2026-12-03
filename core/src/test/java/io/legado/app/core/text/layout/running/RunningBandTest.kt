package io.legado.app.core.text.layout.running

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 页带规格单测：负高钳制留痕、关掉的带占位归零。纯 JVM 夹具，不读资产、不联网。
 */
class RunningBandTest {

    // ① 页眉 / 页脚带高 <0：判 invalid 钳 0；呼吸间距 <0：钳 0 标 clamped。
    @Test
    fun `negative heights clamp to zero with invalid and clamped marks`() {
        val band = RunningBand.of(
            headerH = -5f,
            footerH = -3f,
            gutterH = -2f,
            vertical = false,
            showHeader = true,
            showFooter = true,
        )
        assertTrue(band.invalid)
        assertTrue(band.clamped)
        assertEquals(0f, band.headerH, 1e-6f)
        assertEquals(0f, band.footerH, 1e-6f)
        assertEquals(0f, band.gutterH, 1e-6f)
    }

    // ② showHeader=false：页眉高归 0 标 suppressedHeader；页脚关掉同口径归 0。
    @Test
    fun `hidden header drops height to zero and flagged suppressed`() {
        val band = RunningBand.of(
            headerH = 40f,
            footerH = 30f,
            gutterH = 8f,
            vertical = false,
            showHeader = false,
            showFooter = true,
        )
        assertTrue(band.suppressedHeader)
        assertFalse(band.suppressedFooter)
        assertEquals(0f, band.headerH, 1e-6f)
        assertEquals(30f, band.footerH, 1e-6f)
        assertEquals(1, band.suppressedBandCount)

        val footerHidden = RunningBand.of(
            headerH = 40f,
            footerH = 30f,
            gutterH = 8f,
            vertical = false,
            showHeader = true,
            showFooter = false,
        )
        assertTrue(footerHidden.suppressedFooter)
        assertEquals(0f, footerHidden.footerH, 1e-6f)
        assertEquals(1, footerHidden.suppressedBandCount)
    }

    // 合法非负规格原样生效，不标 invalid / clamped / suppressed。
    @Test
    fun `valid band passes through`() {
        val band = RunningBand.of(40f, 30f, 8f, false, true, true)
        assertFalse(band.invalid)
        assertFalse(band.clamped)
        assertFalse(band.suppressed)
        assertEquals(40f, band.headerH, 1e-6f)
        assertEquals(30f, band.footerH, 1e-6f)
        assertEquals(8f, band.gutterH, 1e-6f)
        assertEquals(0, band.suppressedBandCount)
    }
}
