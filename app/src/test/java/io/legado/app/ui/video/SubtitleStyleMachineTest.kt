package io.legado.app.ui.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字幕样式档状态机单测（纯 JVM，只用 org.junit，不引 Android / androidx / 播放器类型）。
 *
 * 覆盖口径：三档字号映射基准 sp、密度换算像素（1.0 / 2.0 / 1.5 / 极端 4.0）、三档衬托各自
 * 要求对比比、无衬托高对比通过、半透明底通过、描边通过、对比不足返回建议而非静默应用、
 * 半透明不足建议描边、非法字号档拒绝、非法衬托档拒绝、非法颜色键拒绝、零 / 负 / 超上界密度拒绝、
 * 非有限对比比拒绝、负对比比拒绝、同输入幂等、同组合重复幂等、档位切换像素变化、拒绝态保留前组合、
 * 色板键合法性、建议字号升档与大档不再升。断言全部针对真实裁决结果。
 */
class SubtitleStyleMachineTest {

    private val machine = SubtitleStyleMachine

    private fun applied(state: SubtitleStyleState) = state as SubtitleStyleState.StyleApplied

    private fun rejected(state: SubtitleStyleState) = state as SubtitleStyleState.Rejected

    private fun insufficient(state: SubtitleStyleState) =
        state as SubtitleStyleState.InsufficientContrast

    private fun converted(state: SubtitleStyleState) = state as SubtitleStyleState.Converted

    @Test
    fun `smallTier_mapsTo14Sp`() {
        assertEquals(14, SubtitleFontTier.SMALL.baseSp)
    }

    @Test
    fun `mediumTier_mapsTo18Sp`() {
        assertEquals(18, SubtitleFontTier.MEDIUM.baseSp)
    }

    @Test
    fun `largeTier_mapsTo22Sp`() {
        assertEquals(22, SubtitleFontTier.LARGE.baseSp)
    }

    @Test
    fun `convert_mediumAtDensity1_0_keeps18Px`() {
        val state = machine.convert(SubtitleFontTier.MEDIUM, 1.0)
        assertEquals(18, converted(state).pixelSizePx)
    }

    @Test
    fun `convert_smallAtDensity2_0_doublesTo28Px`() {
        val state = machine.convert(SubtitleFontTier.SMALL, 2.0)
        assertEquals(28, converted(state).pixelSizePx)
    }

    @Test
    fun `convert_largeAtDensity1_5_roundsTo33Px`() {
        val state = machine.convert(SubtitleFontTier.LARGE, 1.5)
        assertEquals(33, converted(state).pixelSizePx)
    }

    @Test
    fun `requiredRatio_none_is4_5`() {
        assertEquals(4.5, machine.requiredRatio(SubtitleBackdropTier.NONE), 0.0)
    }

    @Test
    fun `requiredRatio_semi_is3_0`() {
        assertEquals(3.0, machine.requiredRatio(SubtitleBackdropTier.SEMI_TRANSPARENT), 0.0)
    }

    @Test
    fun `requiredRatio_outline_is3_0`() {
        assertEquals(3.0, machine.requiredRatio(SubtitleBackdropTier.OUTLINE), 0.0)
    }

    @Test
    fun `configure_noneHighContrast_applied`() {
        val state = machine.configure(
            fontName = "MEDIUM",
            backdropName = "NONE",
            colorToken = "text-primary",
            density = 1.0,
            measuredContrast = 5.0,
        )
        val applied = applied(state)
        assertEquals(18, applied.pixelSizePx)
        assertEquals(5.0, applied.contrastRatio, 0.0)
        assertEquals(SubtitleFontTier.MEDIUM, applied.style.font)
    }

    @Test
    fun `configure_semiPasses_3_4`() {
        val state = machine.configure(
            fontName = "SMALL",
            backdropName = "SEMI_TRANSPARENT",
            colorToken = "bg-page",
            density = 1.0,
            measuredContrast = 3.4,
        )
        assertTrue(state is SubtitleStyleState.StyleApplied)
        assertEquals(3.4, applied(state).contrastRatio, 0.0)
    }

    @Test
    fun `configure_outlinePasses_3_1`() {
        val state = machine.configure(
            fontName = "LARGE",
            backdropName = "OUTLINE",
            colorToken = "brand-gold",
            density = 1.0,
            measuredContrast = 3.1,
        )
        assertTrue(state is SubtitleStyleState.StyleApplied)
        assertEquals(SubtitleBackdropTier.OUTLINE, applied(state).style.backdrop)
    }

    @Test
    fun `configure_noneLowContrast_insufficientWithSemiSuggestion`() {
        val state = machine.configure(
            fontName = "MEDIUM",
            backdropName = "NONE",
            colorToken = "text-tertiary",
            density = 1.0,
            measuredContrast = 3.2,
        )
        val bad = insufficient(state)
        assertEquals(3.2, bad.measuredRatio, 0.0)
        assertEquals(4.5, bad.requiredRatio, 0.0)
        assertEquals(SubtitleBackdropTier.SEMI_TRANSPARENT, bad.suggestion.backdrop)
        // 对比不足不得被当作生效样式。
        assertFalse(state is SubtitleStyleState.StyleApplied)
    }

    @Test
    fun `configure_semiLowContrast_suggestsOutline`() {
        val state = machine.configure(
            fontName = "MEDIUM",
            backdropName = "SEMI_TRANSPARENT",
            colorToken = "text-secondary",
            density = 1.0,
            measuredContrast = 2.0,
        )
        val bad = insufficient(state)
        assertEquals(3.0, bad.requiredRatio, 0.0)
        assertEquals(SubtitleBackdropTier.OUTLINE, bad.suggestion.backdrop)
    }

    @Test
    fun `configure_unknownFont_rejected`() {
        val state = machine.configure(
            fontName = "HUGE",
            backdropName = "NONE",
            colorToken = "text-primary",
            density = 1.0,
            measuredContrast = 5.0,
        )
        val reason = rejected(state).reason
        assertTrue(reason is StyleRejectReason.UnknownFontTier)
        assertEquals("HUGE", (reason as StyleRejectReason.UnknownFontTier).requested)
    }

    @Test
    fun `configure_unknownBackdrop_rejected`() {
        val state = machine.configure(
            fontName = "MEDIUM",
            backdropName = "SHADOW",
            colorToken = "text-primary",
            density = 1.0,
            measuredContrast = 5.0,
        )
        val reason = rejected(state).reason
        assertTrue(reason is StyleRejectReason.UnknownBackdropTier)
    }

    @Test
    fun `configure_illegalColorKey_rejected`() {
        val state = machine.configure(
            fontName = "MEDIUM",
            backdropName = "NONE",
            colorToken = "text-purple",
            density = 1.0,
            measuredContrast = 5.0,
        )
        val reason = rejected(state).reason
        assertTrue(reason is StyleRejectReason.IllegalColorKey)
        assertEquals("text-purple", (reason as StyleRejectReason.IllegalColorKey).requested)
    }

    @Test
    fun `configure_zeroDensity_rejected`() {
        val state = machine.configure(
            fontName = "MEDIUM",
            backdropName = "NONE",
            colorToken = "text-primary",
            density = 0.0,
            measuredContrast = 5.0,
        )
        assertTrue(rejected(state).reason is StyleRejectReason.IllegalDensity)
    }

    @Test
    fun `configure_negativeDensity_rejected`() {
        val state = machine.configure(
            fontName = "MEDIUM",
            backdropName = "NONE",
            colorToken = "text-primary",
            density = -0.5,
            measuredContrast = 5.0,
        )
        assertTrue(rejected(state).reason is StyleRejectReason.IllegalDensity)
    }

    @Test
    fun `configure_densityAbove4_rejected`() {
        val state = machine.configure(
            fontName = "MEDIUM",
            backdropName = "NONE",
            colorToken = "text-primary",
            density = 4.1,
            measuredContrast = 5.0,
        )
        assertTrue(rejected(state).reason is StyleRejectReason.IllegalDensity)
    }

    @Test
    fun `convert_illegalDensity_rejected`() {
        val state = machine.convert(SubtitleFontTier.MEDIUM, 0.0)
        assertTrue(rejected(state).reason is StyleRejectReason.IllegalDensity)
        assertNull(rejected(state).previous)
    }

    @Test
    fun `configure_nonFiniteContrast_rejected`() {
        val state = machine.configure(
            fontName = "MEDIUM",
            backdropName = "NONE",
            colorToken = "text-primary",
            density = 1.0,
            measuredContrast = Double.NaN,
        )
        assertTrue(rejected(state).reason is StyleRejectReason.NonFiniteContrast)
    }

    @Test
    fun `configure_negativeContrast_rejected`() {
        val state = machine.configure(
            fontName = "MEDIUM",
            backdropName = "NONE",
            colorToken = "text-primary",
            density = 1.0,
            measuredContrast = -1.0,
        )
        assertTrue(rejected(state).reason is StyleRejectReason.NonFiniteContrast)
    }

    @Test
    fun `configure_sameInputTwice_isIdempotent`() {
        val first = machine.configure(
            fontName = "LARGE",
            backdropName = "OUTLINE",
            colorToken = "brand-copper",
            density = 2.0,
            measuredContrast = 3.6,
        )
        val second = machine.configure(
            fontName = "LARGE",
            backdropName = "OUTLINE",
            colorToken = "brand-copper",
            density = 2.0,
            measuredContrast = 3.6,
        )
        assertEquals(first, second)
    }

    @Test
    fun `configure_sameComboRepeat_keepsSameStyle`() {
        val first = machine.configure(
            fontName = "MEDIUM",
            backdropName = "SEMI_TRANSPARENT",
            colorToken = "stone-blue",
            density = 1.0,
            measuredContrast = 4.0,
        )
        val second = machine.reduce(
            applied(first).let { SubtitleStyleState.StyleApplied(it.style, it.contrastRatio, it.pixelSizePx) },
            SubtitleStyleEvent.Configure("MEDIUM", "SEMI_TRANSPARENT", "stone-blue", 1.0, 4.0),
        )
        assertEquals(applied(first).style, applied(second).style)
        assertEquals(applied(first).pixelSizePx, applied(second).pixelSizePx)
    }

    @Test
    fun `convert_extremeDensity4_0_accepted`() {
        val state = machine.convert(SubtitleFontTier.LARGE, 4.0)
        assertEquals(88, converted(state).pixelSizePx)
    }

    @Test
    fun `configure_tierSwitch_smallToLarge_changesPixelSize`() {
        val small = machine.configure(
            fontName = "SMALL",
            backdropName = "NONE",
            colorToken = "text-primary",
            density = 1.0,
            measuredContrast = 5.0,
        )
        val large = machine.configure(
            fontName = "LARGE",
            backdropName = "NONE",
            colorToken = "text-primary",
            density = 1.0,
            measuredContrast = 5.0,
        )
        assertEquals(14, applied(small).pixelSizePx)
        assertEquals(22, applied(large).pixelSizePx)
    }

    @Test
    fun `rejected_keepsPreviousStyle`() {
        val prior = machine.configure(
            fontName = "MEDIUM",
            backdropName = "OUTLINE",
            colorToken = "text-accent",
            density = 1.0,
            measuredContrast = 3.5,
        )
        val broken = machine.configure(
            fontName = "NO_SUCH",
            backdropName = "OUTLINE",
            colorToken = "text-accent",
            density = 1.0,
            measuredContrast = 3.5,
            previous = applied(prior).style,
        )
        assertEquals(applied(prior).style, rejected(broken).previous)
    }

    @Test
    fun `isValidColorKey_registeredTokenTrue_unknownFalse`() {
        assertTrue(machine.isValidColorKey("text-primary"))
        assertTrue(machine.isValidColorKey("bg-overlay"))
        assertFalse(machine.isValidColorKey("neon-green"))
        assertFalse(machine.isValidColorKey(null))
    }

    @Test
    fun `suggest_bumpsFontWhenNotLargest`() {
        val state = machine.configure(
            fontName = "SMALL",
            backdropName = "NONE",
            colorToken = "text-tertiary",
            density = 1.0,
            measuredContrast = 2.0,
        )
        val suggestion = insufficient(state).suggestion
        assertEquals(SubtitleFontTier.MEDIUM, suggestion.font)
    }

    @Test
    fun `suggest_largestFont_noBiggerFont`() {
        val state = machine.configure(
            fontName = "LARGE",
            backdropName = "OUTLINE",
            colorToken = "text-tertiary",
            density = 1.0,
            measuredContrast = 2.0,
        )
        val suggestion = insufficient(state).suggestion
        assertNull(suggestion.font)
    }

    @Test
    fun `reduce_dispatchConvert_matchesDirectConvert`() {
        val direct = machine.convert(SubtitleFontTier.MEDIUM, 2.0)
        val viaEvent = machine.reduce(
            SubtitleStyleState.Converted(SubtitleFontTier.MEDIUM, 18),
            SubtitleStyleEvent.ConvertFontSize(SubtitleFontTier.MEDIUM, 2.0),
        )
        assertEquals(direct, viaEvent)
    }

    @Test
    fun `fontTierTable_orderIsSmallMediumLarge`() {
        val sp = SubtitleFontTier.ordered.map { it.baseSp }
        assertEquals(listOf(14, 18, 22), sp)
        assertTrue(sp == sp.sorted())
    }
}
