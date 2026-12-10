package io.legado.app.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * WB277 · 文字前景对比度阈值判定与回退选色状态机单测（纯 JVM，零平台依赖）。
 *
 * 覆盖：五类拒绝分支（通道越界 / alpha 非不透明 / 挡位未知 / 阈值非法 / 双色相同）、首对原值达标、
 * 取反复试达标、两试皆不足端点回退与并列确定序、挡位默认阈值分流、显式阈值覆盖、比值与亮度纯函数、
 * 事件归约与入口直出同口径。断言落到具体原因码、生效来源、方案、通道值与比值容差。
 *
 * 夹具比值口径：WCAG sRGB 相对亮度 + (L+0.05)/(L+0.05) 公式手算锁定（W23 参考实现预验，
 * 不作编译 / 单测通过证据）；比值断言容差 1e-6，尾差不放宽判定。
 */
class ThemeContrastResolverTest {

    private val ink = ThemeContrastRgb(0x1A, 0x14, 0x10)
    private val paper = ThemeContrastRgb(0xF7, 0xF1, 0xE6)
    private val gold = ThemeContrastRgb(0xD4, 0xA5, 0x4A)
    private val red = ThemeContrastRgb(0xC2, 0x3B, 0x2E)
    private val midGray = ThemeContrastRgb(128, 128, 128)

    private fun resolve(
        foreground: ThemeContrastRgb,
        background: ThemeContrastRgb,
        tier: ThemeFontSizeTier? = ThemeFontSizeTier.BODY,
        foregroundAlpha: Int = ThemeContrastLimits.OPAQUE_ALPHA,
        backgroundAlpha: Int = ThemeContrastLimits.OPAQUE_ALPHA,
        explicitThreshold: Double? = null,
    ): ThemeContrastState = ThemeContrastResolver.resolve(
        foreground = foreground,
        background = background,
        tier = tier,
        foregroundAlpha = foregroundAlpha,
        backgroundAlpha = backgroundAlpha,
        explicitThreshold = explicitThreshold,
    )

    private fun rejected(state: ThemeContrastState): ThemeContrastState.Rejected =
        state as ThemeContrastState.Rejected

    private fun accepted(state: ThemeContrastState): ThemeContrastState.Accepted =
        state as ThemeContrastState.Accepted

    private fun terminal(state: ThemeContrastState): ThemeContrastState.FallbackTerminal =
        state as ThemeContrastState.FallbackTerminal

    private fun ratioEquals(actual: Double, expected: Double) {
        assertTrue("比值 $actual 应≈ $expected", abs(actual - expected) <= 1e-6)
    }

    // ─────────────────────────── 拒绝分支 ───────────────────────────

    @Test
    fun `red channel over 255 rejected with CHANNEL_OUT_OF_RANGE`() {
        val bad = ThemeContrastRgb(256, 14, 16)
        val state = rejected(resolve(bad, paper))
        assertEquals(ThemeContrastRejectReason.CHANNEL_OUT_OF_RANGE, state.reason)
        assertTrue(state.message.contains("256"))
    }

    @Test
    fun `green channel below zero rejected with CHANNEL_OUT_OF_RANGE`() {
        val bad = ThemeContrastRgb(26, -1, 16)
        val state = rejected(resolve(bad, paper))
        assertEquals(ThemeContrastRejectReason.CHANNEL_OUT_OF_RANGE, state.reason)
        assertTrue(state.message.contains("-1"))
    }

    @Test
    fun `blue channel over 255 on background rejected with CHANNEL_OUT_OF_RANGE`() {
        val bad = ThemeContrastRgb(26, 20, 300)
        val state = rejected(resolve(ink, bad))
        assertEquals(ThemeContrastRejectReason.CHANNEL_OUT_OF_RANGE, state.reason)
    }

    @Test
    fun `foreground alpha non opaque rejected with ALPHA_NOT_OPAQUE`() {
        val state = rejected(resolve(ink, paper, foregroundAlpha = 128))
        assertEquals(ThemeContrastRejectReason.ALPHA_NOT_OPAQUE, state.reason)
        assertTrue(state.message.contains("128"))
    }

    @Test
    fun `background alpha zero rejected with ALPHA_NOT_OPAQUE`() {
        val state = rejected(resolve(ink, paper, backgroundAlpha = 0))
        assertEquals(ThemeContrastRejectReason.ALPHA_NOT_OPAQUE, state.reason)
        assertTrue(state.message.contains("0"))
    }

    @Test
    fun `null tier rejected with TIER_UNKNOWN`() {
        val state = rejected(resolve(ink, paper, tier = null))
        assertEquals(ThemeContrastRejectReason.TIER_UNKNOWN, state.reason)
    }

    @Test
    fun `zero explicit threshold rejected with THRESHOLD_INVALID`() {
        val state = rejected(resolve(ink, paper, explicitThreshold = 0.0))
        assertEquals(ThemeContrastRejectReason.THRESHOLD_INVALID, state.reason)
    }

    @Test
    fun `negative explicit threshold rejected with THRESHOLD_INVALID`() {
        val state = rejected(resolve(ink, paper, explicitThreshold = -1.5))
        assertEquals(ThemeContrastRejectReason.THRESHOLD_INVALID, state.reason)
        assertTrue(state.message.contains("-1.5"))
    }

    @Test
    fun `NaN explicit threshold rejected with THRESHOLD_INVALID`() {
        val state = rejected(resolve(ink, paper, explicitThreshold = Double.NaN))
        assertEquals(ThemeContrastRejectReason.THRESHOLD_INVALID, state.reason)
    }

    @Test
    fun `infinite explicit threshold rejected with THRESHOLD_INVALID`() {
        val state = rejected(resolve(ink, paper, explicitThreshold = Double.POSITIVE_INFINITY))
        assertEquals(ThemeContrastRejectReason.THRESHOLD_INVALID, state.reason)
    }

    @Test
    fun `identical colors rejected with IDENTICAL_COLORS`() {
        val state = rejected(resolve(midGray, midGray))
        assertEquals(ThemeContrastRejectReason.IDENTICAL_COLORS, state.reason)
    }

    // ─────────────────────────── 达标与回退 ───────────────────────────

    @Test
    fun `ink on paper passes body tier as ORIGINAL pairing`() {
        val state = accepted(resolve(ink, paper))
        assertEquals(ThemePairingSource.ORIGINAL, state.source)
        assertEquals(ThemeFontSizeTier.BODY, state.tier)
        assertEquals(ThemeContrastLimits.BODY_MIN, state.threshold, 1e-12)
        ratioEquals(state.ratio, 16.222425)
        assertEquals(ink, state.foreground)
        assertEquals(paper, state.background)
    }

    @Test
    fun `red on paper passes body threshold 4 dot 5`() {
        val state = accepted(resolve(red, paper))
        assertEquals(ThemePairingSource.ORIGINAL, state.source)
        ratioEquals(state.ratio, 4.718373)
    }

    @Test
    fun `gold failing original passes after foreground invert as INVERTED pairing`() {
        val state = accepted(resolve(gold, paper))
        assertEquals(ThemePairingSource.INVERTED, state.source)
        assertEquals(ThemeContrastRgb(43, 90, 181), state.foreground)
        assertEquals(paper, state.background)
        ratioEquals(state.ratio, 5.778818)
    }

    @Test
    fun `both original and inverted fail falls back to terminal ink on paper`() {
        val state = terminal(resolve(midGray, paper))
        assertEquals(ThemeTerminalScheme.INK_ON_PAPER, state.scheme)
        assertEquals(ThemeContrastLimits.TERMINAL_INK, state.foreground)
        assertEquals(ThemeContrastLimits.TERMINAL_PAPER, state.background)
        ratioEquals(state.ratio, 16.222425)
        ratioEquals(state.originalRatio, 3.513042)
        ratioEquals(state.invertedRatio, 3.561669)
    }

    @Test
    fun `terminal tie keeps deterministic ink on paper order`() {
        val state = terminal(resolve(midGray, paper))
        val symmetric = ThemeContrastResolver.contrastRatio(
            ThemeContrastLimits.TERMINAL_PAPER,
            ThemeContrastLimits.TERMINAL_INK,
        )
        ratioEquals(symmetric, state.ratio)
        assertEquals(ThemeTerminalScheme.INK_ON_PAPER, state.scheme)
    }

    @Test
    fun `large tier default threshold is 3 dot 0 and inverted pairing passes`() {
        val lightGray = ThemeContrastRgb(140, 140, 140)
        val state = accepted(resolve(lightGray, paper, tier = ThemeFontSizeTier.LARGE))
        assertEquals(ThemeFontSizeTier.LARGE, state.tier)
        assertEquals(ThemeContrastLimits.LARGE_MIN, state.threshold, 1e-12)
        assertEquals(ThemePairingSource.INVERTED, state.source)
    }

    @Test
    fun `red on paper passes large tier with default 3 dot 0 threshold`() {
        val state = accepted(resolve(red, paper, tier = ThemeFontSizeTier.LARGE))
        assertEquals(ThemePairingSource.ORIGINAL, state.source)
        assertEquals(ThemeContrastLimits.LARGE_MIN, state.threshold, 1e-12)
    }

    @Test
    fun `valid explicit threshold overrides tier default`() {
        val state = accepted(resolve(ink, paper, explicitThreshold = 10.0))
        assertEquals(10.0, state.threshold, 1e-12)
        assertTrue(state.ratio >= 10.0)
    }

    // ─────────────────────────── 纯函数工具 ───────────────────────────

    @Test
    fun `contrast ratio of pure black and pure white is 21`() {
        val black = ThemeContrastRgb(0, 0, 0)
        val white = ThemeContrastRgb(255, 255, 255)
        ratioEquals(ThemeContrastResolver.contrastRatio(black, white), 21.0)
    }

    @Test
    fun `contrast ratio of identical color is 1`() {
        ratioEquals(ThemeContrastResolver.contrastRatio(midGray, midGray), 1.0)
    }

    @Test
    fun `invert complements every channel against 255`() {
        // 255−c：ink=(26,20,16) → (229,235,239)。
        assertEquals(ThemeContrastRgb(229, 235, 239), ThemeContrastResolver.invert(ink))
    }

    @Test
    fun `relative luminance of black is zero and white is one`() {
        ratioEquals(ThemeContrastResolver.relativeLuminance(ThemeContrastRgb(0, 0, 0)), 0.0)
        ratioEquals(ThemeContrastResolver.relativeLuminance(ThemeContrastRgb(255, 255, 255)), 1.0)
    }

    @Test
    fun `reduce check event returns same result as direct resolve`() {
        val event = ThemeContrastEvent.Check(ink, paper, ThemeFontSizeTier.BODY)
        val viaReduce = ThemeContrastResolver.reduce(ThemeContrastState.Rejected(
            ThemeContrastRejectReason.TIER_UNKNOWN, "stale",
        ), event)
        val direct = resolve(ink, paper)
        assertEquals(direct::class, viaReduce::class)
        assertEquals((direct as ThemeContrastState.Accepted).ratio,
            (viaReduce as ThemeContrastState.Accepted).ratio, 1e-12)
    }

    @Test
    fun `terminal state records both failing trial ratios`() {
        val state = terminal(resolve(midGray, paper))
        assertTrue(state.originalRatio < ThemeContrastLimits.BODY_MIN)
        assertTrue(state.invertedRatio < ThemeContrastLimits.BODY_MIN)
        assertTrue(state.ratio >= ThemeContrastLimits.BODY_MIN)
    }
}
