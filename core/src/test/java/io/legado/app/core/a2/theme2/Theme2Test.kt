package io.legado.app.core.a2.theme2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * theme2 三包件（Palette / Contrast / ThemeStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：四槽缺槽派生标 assumed、透明色判 invalid 回落默认；
 * WCAG 比值纯黑纯白不除零、低于 4.5 标 lowContrast 并给加深量；统计快照与操作逐项对账。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class Theme2Test {

    private val black = 0xFF000000.toInt()
    private val white = 0xFFFFFFFF.toInt()

    /** 正常：四槽全给合法色，原样落盘，无 assumed 无 invalid。 */
    @Test
    fun fullPaletteKeepsInputs() {
        val palette = Palette(
            mapOf(
                PaletteSlot.BACKGROUND to white,
                PaletteSlot.BODY to black,
                PaletteSlot.ACCENT to 0xFF9A6A33.toInt(),
                PaletteSlot.MUTED to 0xFF8D8477.toInt(),
            )
        )
        assertEquals(0, palette.assumedCount)
        assertEquals(0, palette.invalidCount)
        assertEquals(white, palette.argb(PaletteSlot.BACKGROUND))
        assertEquals(black, palette.argb(PaletteSlot.BODY))
        assertFalse(palette.slot(PaletteSlot.BODY).assumed)
        assertFalse(palette.slot(PaletteSlot.BODY).invalid)
    }

    /** 边界：只给背景，其余三槽缺输入，全部标 assumed 并由同色系派生。 */
    @Test
    fun missingSlotsDerivedAndAssumed() {
        val palette = Palette(mapOf(PaletteSlot.BACKGROUND to white))
        assertEquals(0, palette.invalidCount)
        assertEquals(3, palette.assumedCount)
        assertTrue(palette.slot(PaletteSlot.BODY).assumed)
        assertTrue(palette.slot(PaletteSlot.ACCENT).assumed)
        assertTrue(palette.slot(PaletteSlot.MUTED).assumed)
        assertEquals(3, palette.assumedSlots().size)
    }

    /** 非法输入：alpha 全透明判 invalid，回落默认色，不进派生支路。 */
    @Test
    fun transparentColorInvalidFallsBack() {
        val palette = Palette(mapOf(PaletteSlot.BODY to 0x00FFFFFF.toInt()))
        assertEquals(1, palette.invalidCount)
        val body = palette.slot(PaletteSlot.BODY)
        assertTrue(body.invalid)
        assertFalse(body.assumed)
        assertTrue((body.argb ushr 24) != 0)
    }

    /** 边界：空输入四槽全缺，全部标 assumed，色板仍可落盘不抛空。 */
    @Test
    fun emptyInputAllAssumed() {
        val palette = Palette(emptyMap())
        assertEquals(4, palette.assumedCount)
        assertEquals(0, palette.invalidCount)
        PaletteSlot.entries.forEach {
            assertTrue(palette.slot(it).assumed)
            assertFalse(palette.slot(it).invalid)
        }
    }

    /** 正常：派生弱化色由正文施主减淡而来，红通道比施主亮，且不等于施主本色。 */
    @Test
    fun derivedMutedIsLightenedFromDonor() {
        val donor = 0xFF2A251E.toInt()
        val palette = Palette(mapOf(PaletteSlot.BODY to donor))
        val muted = palette.argb(PaletteSlot.MUTED)
        val donorRed = (donor ushr 16) and 0xFF
        val mutedRed = (muted ushr 16) and 0xFF
        assertTrue(mutedRed > donorRed)
        assertTrue(palette.slot(PaletteSlot.MUTED).assumed)
    }

    /** 正常：纯黑正文压纯白背景，对比度 21.0，达标无加深建议。 */
    @Test
    fun blackOnWhitePasses() {
        val check = Contrast.check(black, white)
        assertFalse(check.invalid)
        assertEquals(21.0, check.ratio, 1e-9)
        assertFalse(check.lowContrast)
        assertEquals(0.0, check.deepenFraction, 1e-9)
    }

    /** 正常：纯白压纯白，比值 1.0，标 lowContrast 并给出加深量。 */
    @Test
    fun whiteOnWhiteIsLowContrast() {
        val check = Contrast.check(white, white)
        assertFalse(check.invalid)
        assertEquals(1.0, check.ratio, 1e-9)
        assertTrue(check.lowContrast)
        assertTrue(check.deepenFraction > 0.0)
        assertTrue(check.deepenFraction <= 1.0)
    }

    /** 非法输入：透明色进复核，标 invalid，比值记 0 不参与画像。 */
    @Test
    fun invalidColorCheckMarksInvalid() {
        val check = Contrast.check(0x00FFFFFF.toInt(), white)
        assertTrue(check.invalid)
        assertEquals(0.0, check.ratio, 1e-9)
        assertFalse(check.lowContrast)
    }

    /** 边界：纯黑压纯黑，亮度同为 0，分母 0.05 不除零，比值为 1.0。 */
    @Test
    fun blackOnBlackNoDivideByZero() {
        val check = Contrast.check(black, black)
        assertFalse(check.invalid)
        assertEquals(1.0, check.ratio, 1e-9)
    }

    /** 对账：加深量被门槛缺口钳在 0..1，达标支路恒为 0。 */
    @Test
    fun deepenFractionBounded() {
        val weak = Contrast.check(0xFFB8B0A4.toInt(), white)
        assertTrue(weak.lowContrast)
        assertTrue(weak.deepenFraction > 0.0)
        assertTrue(weak.deepenFraction <= 1.0)
        val strong = Contrast.check(black, white)
        assertEquals(0.0, strong.deepenFraction, 1e-9)
    }

    /** 对账：色板上报后 assumed/invalid 与各槽派生次数逐项一致。 */
    @Test
    fun recorderPaletteCountersMatch() {
        val recorder = ThemeStatsRecorder()
        recorder.recordPalette(Palette(mapOf(PaletteSlot.BODY to 0x00FFFFFF.toInt())))
        val stats = recorder.snapshot()
        assertEquals(3L, stats.assumed)
        assertEquals(1L, stats.invalid)
        assertEquals(1L, stats.derivedPerSlot[PaletteSlot.BACKGROUND])
        assertEquals(1L, stats.derivedPerSlot[PaletteSlot.ACCENT])
        assertEquals(1L, stats.derivedPerSlot[PaletteSlot.MUTED])
    }

    /** 对账：复核混合达标/低对比/非法三条支路，分母与平均比值只算有效支路。 */
    @Test
    fun recorderContrastBranches() {
        val recorder = ThemeStatsRecorder()
        recorder.recordContrast(Contrast.check(black, white))
        recorder.recordContrast(Contrast.check(white, white))
        recorder.recordContrast(Contrast.check(0x00FFFFFF.toInt(), white))
        val stats = recorder.snapshot()
        assertEquals(2L, stats.contrastChecked)
        assertEquals(1L, stats.lowContrast)
        assertEquals(1L, stats.invalid)
        assertEquals(1L, stats.contrastPassed)
        assertEquals((21.0 + 1.0) / 2.0, stats.averageContrast, 1e-9)
    }

    /** 边界：Empty 快照各计数归零，平均对比度 0，不除零。 */
    @Test
    fun emptyStatsZeroed() {
        assertEquals(0L, ThemeStats.Empty.assumed)
        assertEquals(0L, ThemeStats.Empty.invalid)
        assertEquals(0L, ThemeStats.Empty.lowContrast)
        assertEquals(0.0, ThemeStats.Empty.averageContrast, 1e-9)
        assertEquals(0L, ThemeStats.Empty.contrastPassed)
    }

    /** 正常：相对亮度纯黑为 0、纯白为 1，夹在中间的灰介于二者之间。 */
    @Test
    fun luminanceRangeBounded() {
        assertEquals(0.0, Contrast.relativeLuminance(black), 1e-9)
        assertEquals(1.0, Contrast.relativeLuminance(white), 1e-9)
        val gray = Contrast.relativeLuminance(0xFF808080.toInt())
        assertTrue(gray > 0.0 && gray < 1.0)
    }
}
