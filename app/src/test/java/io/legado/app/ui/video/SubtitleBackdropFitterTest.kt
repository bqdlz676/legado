package io.legado.app.ui.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字幕背景条 / 描边尺寸适配纯函数单测（纯 JVM，只用 org.junit，不引 Android / androidx /
 * 播放器类型）。
 *
 * 覆盖口径：正常适配（描边关 / 描边开）、行距系数派生、六类拒绝（字号非正、行数 0、可用区非正、
 * 安全区超可用区、字号越界、描边超内边距）、可用区偏窄收缩内边距且矩形非负、收缩到下限仍放不下
 * 拒绝、圆角封顶、安全区偏移矩形原点、矩形宽度算术、描边关闭时忽略注入描边宽、同输入幂等。
 * 断言全部针对真实裁决结果，不断言空串与恒真。
 */
class SubtitleBackdropFitterTest {

    private val fitter = SubtitleBackdropFitter

    private val zeroSafe = SubtitleBackdropSafeArea(0.0, 0.0, 0.0, 0.0)

    private fun fitted(state: SubtitleBackdropState) =
        state as SubtitleBackdropState.Fitted

    private fun rejected(state: SubtitleBackdropState) =
        state as SubtitleBackdropState.Rejected

    @Test
    fun `fit_outlineOff_producesPositiveRectAndZeroStroke`() {
        val state = fitter.fit(
            fontSp = 18.0,
            lineCount = 2,
            usableWidth = 1080.0,
            usableHeight = 1920.0,
            safeArea = zeroSafe,
            outlineEnabled = false,
        )
        val result = fitted(state)
        assertEquals(0.0, result.metrics.strokeWidth, 0.0)
        assertTrue(result.textRect.width > 0.0)
        assertTrue(result.textRect.height > 0.0)
        assertFalse(result.shrunkPad)
        assertNull(result.shrinkNote)
    }

    @Test
    fun `fit_outlineOn_producesPositiveStrokeAndPositiveRect`() {
        val state = fitter.fit(
            fontSp = 18.0,
            lineCount = 2,
            usableWidth = 1080.0,
            usableHeight = 1920.0,
            safeArea = zeroSafe,
            outlineEnabled = true,
        )
        val result = fitted(state)
        assertTrue(result.metrics.strokeWidth > 0.0)
        assertTrue(result.textRect.width > 0.0)
        assertTrue(result.textRect.height > 0.0)
    }

    @Test
    fun `lineHeight_usesSpacingRatio1_8`() {
        assertEquals(32.4, fitter.lineHeight(18.0), 0.0)
        assertEquals(21.6, fitter.lineHeight(12.0), 0.0)
    }

    @Test
    fun `fit_fontBelowMin_rejectsOutOfRange`() {
        val state = fitter.fit(
            fontSp = 10.0,
            lineCount = 2,
            usableWidth = 1080.0,
            usableHeight = 1920.0,
            safeArea = zeroSafe,
            outlineEnabled = false,
        )
        val reason = rejected(state).reason
        assertTrue(reason is SubtitleBackdropRejectReason.FontOutOfRange)
        assertEquals(10.0, (reason as SubtitleBackdropRejectReason.FontOutOfRange).attempted, 0.0)
    }

    @Test
    fun `fit_fontAboveMax_rejectsOutOfRange`() {
        val state = fitter.fit(
            fontSp = 40.0,
            lineCount = 2,
            usableWidth = 1080.0,
            usableHeight = 1920.0,
            safeArea = zeroSafe,
            outlineEnabled = false,
        )
        val reason = rejected(state).reason
        assertTrue(reason is SubtitleBackdropRejectReason.FontOutOfRange)
        assertEquals(40.0, (reason as SubtitleBackdropRejectReason.FontOutOfRange).attempted, 0.0)
    }

    @Test
    fun `fit_fontZero_rejectsIllegalFontSize`() {
        val state = fitter.fit(
            fontSp = 0.0,
            lineCount = 2,
            usableWidth = 1080.0,
            usableHeight = 1920.0,
            safeArea = zeroSafe,
            outlineEnabled = false,
        )
        assertTrue(rejected(state).reason is SubtitleBackdropRejectReason.IllegalFontSize)
    }

    @Test
    fun `fit_fontNegative_rejectsIllegalFontSize`() {
        val state = fitter.fit(
            fontSp = -3.0,
            lineCount = 2,
            usableWidth = 1080.0,
            usableHeight = 1920.0,
            safeArea = zeroSafe,
            outlineEnabled = false,
        )
        val reason = rejected(state).reason
        assertTrue(reason is SubtitleBackdropRejectReason.IllegalFontSize)
        assertEquals(-3.0, (reason as SubtitleBackdropRejectReason.IllegalFontSize).attempted, 0.0)
    }

    @Test
    fun `fit_lineCountZero_rejectsIllegalLineCount`() {
        val state = fitter.fit(
            fontSp = 18.0,
            lineCount = 0,
            usableWidth = 1080.0,
            usableHeight = 1920.0,
            safeArea = zeroSafe,
            outlineEnabled = false,
        )
        val reason = rejected(state).reason
        assertTrue(reason is SubtitleBackdropRejectReason.IllegalLineCount)
        assertEquals(0, (reason as SubtitleBackdropRejectReason.IllegalLineCount).attempted)
    }

    @Test
    fun `fit_lineCountNegative_rejectsIllegalLineCount`() {
        val state = fitter.fit(
            fontSp = 18.0,
            lineCount = -1,
            usableWidth = 1080.0,
            usableHeight = 1920.0,
            safeArea = zeroSafe,
            outlineEnabled = false,
        )
        assertTrue(rejected(state).reason is SubtitleBackdropRejectReason.IllegalLineCount)
    }

    @Test
    fun `fit_usableWidthZero_rejectsIllegalUsableArea`() {
        val state = fitter.fit(
            fontSp = 18.0,
            lineCount = 2,
            usableWidth = 0.0,
            usableHeight = 1920.0,
            safeArea = zeroSafe,
            outlineEnabled = false,
        )
        assertTrue(rejected(state).reason is SubtitleBackdropRejectReason.IllegalUsableArea)
    }

    @Test
    fun `fit_usableHeightNegative_rejectsIllegalUsableArea`() {
        val state = fitter.fit(
            fontSp = 18.0,
            lineCount = 2,
            usableWidth = 1080.0,
            usableHeight = -5.0,
            safeArea = zeroSafe,
            outlineEnabled = false,
        )
        val reason = rejected(state).reason
        assertTrue(reason is SubtitleBackdropRejectReason.IllegalUsableArea)
        assertEquals(-5.0, (reason as SubtitleBackdropRejectReason.IllegalUsableArea).attemptedHeight, 0.0)
    }

    @Test
    fun `fit_safeAreaExceedsWidth_rejectsSafeArea`() {
        val safe = SubtitleBackdropSafeArea(600.0, 0.0, 600.0, 0.0)
        val state = fitter.fit(
            fontSp = 18.0,
            lineCount = 2,
            usableWidth = 1080.0,
            usableHeight = 1920.0,
            safeArea = safe,
            outlineEnabled = false,
        )
        assertTrue(rejected(state).reason is SubtitleBackdropRejectReason.SafeAreaExceedsUsable)
    }

    @Test
    fun `fit_safeAreaExceedsHeight_rejectsSafeArea`() {
        val safe = SubtitleBackdropSafeArea(0.0, 300.0, 0.0, 300.0)
        val state = fitter.fit(
            fontSp = 18.0,
            lineCount = 2,
            usableWidth = 1080.0,
            usableHeight = 500.0,
            safeArea = safe,
            outlineEnabled = false,
        )
        assertTrue(rejected(state).reason is SubtitleBackdropRejectReason.SafeAreaExceedsUsable)
    }

    @Test
    fun `fit_negativeSafeInset_rejectsSafeArea`() {
        val safe = SubtitleBackdropSafeArea(-1.0, 0.0, 0.0, 0.0)
        val state = fitter.fit(
            fontSp = 18.0,
            lineCount = 2,
            usableWidth = 1080.0,
            usableHeight = 1920.0,
            safeArea = safe,
            outlineEnabled = false,
        )
        assertTrue(rejected(state).reason is SubtitleBackdropRejectReason.SafeAreaExceedsUsable)
    }

    @Test
    fun `fit_strokeOverrideOverPad_rejectsOutlineStrokeOverPad`() {
        val state = fitter.fit(
            fontSp = 18.0,
            lineCount = 2,
            usableWidth = 1080.0,
            usableHeight = 1920.0,
            safeArea = zeroSafe,
            outlineEnabled = true,
            strokeOverride = 99.0,
        )
        val reason = rejected(state).reason
        assertTrue(reason is SubtitleBackdropRejectReason.OutlineStrokeOverPad)
        assertEquals(99.0, (reason as SubtitleBackdropRejectReason.OutlineStrokeOverPad).attemptedStroke, 0.0)
    }

    @Test
    fun `fit_narrowArea_shrinksPadAndKeepsRectNonNegative`() {
        val state = fitter.fit(
            fontSp = 18.0,
            lineCount = 2,
            usableWidth = 12.0,
            usableHeight = 1920.0,
            safeArea = zeroSafe,
            outlineEnabled = false,
        )
        val result = fitted(state)
        assertTrue(result.shrunkPad)
        assertTrue(result.shrinkNote != null)
        assertTrue(result.textRect.width >= 0.0)
        assertTrue(result.textRect.height > 0.0)
        assertTrue(result.metrics.padHorizontal < 18.0 * SubtitleBackdropPolicy.PAD_RATIO_X)
    }

    @Test
    fun `fit_tinyAreaAfterFloorStillFails_rejectsIllegalUsableArea`() {
        val state = fitter.fit(
            fontSp = 18.0,
            lineCount = 2,
            usableWidth = 1.0,
            usableHeight = 1.0,
            safeArea = zeroSafe,
            outlineEnabled = false,
        )
        assertTrue(rejected(state).reason is SubtitleBackdropRejectReason.IllegalUsableArea)
    }

    @Test
    fun `fit_isIdempotent_sameInputProducesSameResult`() {
        val first = fitter.fit(
            fontSp = 18.0,
            lineCount = 2,
            usableWidth = 1080.0,
            usableHeight = 1920.0,
            safeArea = zeroSafe,
            outlineEnabled = true,
        )
        val second = fitter.fit(
            fontSp = 18.0,
            lineCount = 2,
            usableWidth = 1080.0,
            usableHeight = 1920.0,
            safeArea = zeroSafe,
            outlineEnabled = true,
        )
        assertEquals(first, second)
    }

    @Test
    fun `fit_largeFont_radiusCappedAtMax`() {
        val state = fitter.fit(
            fontSp = 32.0,
            lineCount = 1,
            usableWidth = 1080.0,
            usableHeight = 1920.0,
            safeArea = zeroSafe,
            outlineEnabled = false,
        )
        val result = fitted(state)
        assertEquals(SubtitleBackdropPolicy.RADIUS_MAX, result.metrics.cornerRadius, 0.0)
    }

    @Test
    fun `fit_safeAreaOffsetsRectOrigin`() {
        val safe = SubtitleBackdropSafeArea(20.0, 30.0, 0.0, 0.0)
        val state = fitter.fit(
            fontSp = 18.0,
            lineCount = 2,
            usableWidth = 1080.0,
            usableHeight = 1920.0,
            safeArea = safe,
            outlineEnabled = false,
        )
        val rect = fitted(state).textRect
        assertEquals(20.0 + 18.0 * SubtitleBackdropPolicy.PAD_RATIO_X, rect.x, 0.0)
        assertEquals(30.0 + 18.0 * SubtitleBackdropPolicy.PAD_RATIO_Y, rect.y, 0.0)
    }

    @Test
    fun `fit_rectWidthEqualsUsableMinusSafeMinusOverlay`() {
        val state = fitter.fit(
            fontSp = 18.0,
            lineCount = 2,
            usableWidth = 1080.0,
            usableHeight = 1920.0,
            safeArea = zeroSafe,
            outlineEnabled = false,
        )
        val result = fitted(state)
        val expectedWidth = 1080.0 - 2.0 * result.metrics.padHorizontal
        val expectedHeight = 1920.0 - 2.0 * result.metrics.padVertical
        assertEquals(expectedWidth, result.textRect.width, 0.0)
        assertEquals(expectedHeight, result.textRect.height, 0.0)
    }

    @Test
    fun `fit_outlineOff_ignoresStrokeOverride`() {
        val state = fitter.fit(
            fontSp = 18.0,
            lineCount = 2,
            usableWidth = 1080.0,
            usableHeight = 1920.0,
            safeArea = zeroSafe,
            outlineEnabled = false,
            strokeOverride = 5.0,
        )
        assertEquals(0.0, fitted(state).metrics.strokeWidth, 0.0)
    }
}
