package io.legado.app.ui.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WB222 · 字幕样式档（SubtitleStyleState / SubtitleStyleMachine）决策表回归 pin 测试。
 *
 * 本件只钉既有行为，不引入新语义：每条断言注释标注被 pin 的源码文件与行号；只用公开签名
 * （[SubtitleStyleMachine.configure] / [SubtitleStyleMachine.convert] /
 * [SubtitleStyleMachine.reduce] / [SubtitleStyleMachine.requiredRatio] 与公开状态、原因码、
 * 策略常量、档位枚举），不反射私有成员、不新增 API。纯 JVM，不引平台 / androidx / 阅读页包类型。
 * 阈值沿用既有实现，不新增口径。
 *
 * 覆盖口径：策略常量现值、主路径已设样式、对比比临界端点（闭区间）、密度上界触顶接受、
 * 字号 / 衬托 / 颜色键 / 密度 / 对比比五条拒绝分支、拒绝态保留前组合、对比不足带建议不静默应用、
 * 大档不再升字号、事件归并与直调一致、同输入幂等。
 */
class VideoPin2SubtitleStyleContractTest {

    private val machine = SubtitleStyleMachine

    private fun applied(state: SubtitleStyleState) = state as SubtitleStyleState.StyleApplied

    private fun rejected(state: SubtitleStyleState) = state as SubtitleStyleState.Rejected

    private fun insufficient(state: SubtitleStyleState) =
        state as SubtitleStyleState.InsufficientContrast

    @Test
    fun `policyConstants_pinnedToExistingSourceValues`() {
        // pin: SubtitleStyleState.kt:27 小档基准 14sp；:32 中档 18sp；:37 大档 22sp。沿用既有实现，不新增口径。
        assertEquals(14, SubtitleStylePolicy.FONT_SP_SMALL)
        assertEquals(18, SubtitleStylePolicy.FONT_SP_MEDIUM)
        assertEquals(22, SubtitleStylePolicy.FONT_SP_LARGE)
        // pin: SubtitleStyleState.kt:43 无衬托要求 4.5；:49 半透明底 3.0；:54 描边 3.0。沿用既有实现，不新增口径。
        assertEquals(4.5, SubtitleStylePolicy.MIN_CONTRAST_NONE, 0.0)
        assertEquals(3.0, SubtitleStylePolicy.MIN_CONTRAST_SEMI, 0.0)
        assertEquals(3.0, SubtitleStylePolicy.MIN_CONTRAST_OUTLINE, 0.0)
        // pin: SubtitleStyleState.kt:60 密度下界（不含）0.0；:66 密度上界（含）4.0。沿用既有实现，不新增口径。
        assertEquals(0.0, SubtitleStylePolicy.DENSITY_MIN_EXCLUSIVE, 0.0)
        assertEquals(4.0, SubtitleStylePolicy.DENSITY_MAX_INCLUSIVE, 0.0)
    }

    @Test
    fun `mainPath_configureHighContrast_appliedWithPixelSize`() {
        // pin: SubtitleStyleMachine.kt:89 组装样式；:90 按密度换算像素字号；:92-93 对比达标落 StyleApplied。
        val state = machine.configure(
            fontName = "MEDIUM",
            backdropName = "NONE",
            colorToken = "text-primary",
            density = 1.0,
            measuredContrast = 5.0,
        )

        val ok = applied(state)
        assertEquals(18, ok.pixelSizePx)
        assertEquals(5.0, ok.contrastRatio, 0.0)
        assertEquals(SubtitleFontTier.MEDIUM, ok.style.font)
        assertEquals(SubtitleBackdropTier.NONE, ok.style.backdrop)
        assertEquals(SubtitleColorKey.TEXT_PRIMARY, ok.style.color)
    }

    @Test
    fun `boundary_contrastExactlyAtRequired_isAccepted`() {
        // pin: SubtitleStyleMachine.kt:92 达标判断为 >=（闭区间）：实测比恰等于要求比仍接受。
        val noneAtLimit = machine.configure(
            fontName = "SMALL",
            backdropName = "NONE",
            colorToken = "bg-page",
            density = 1.0,
            measuredContrast = SubtitleStylePolicy.MIN_CONTRAST_NONE,
        )
        assertTrue(noneAtLimit is SubtitleStyleState.StyleApplied)

        val semiAtLimit = machine.configure(
            fontName = "MEDIUM",
            backdropName = "SEMI_TRANSPARENT",
            colorToken = "stone-blue",
            density = 1.0,
            measuredContrast = SubtitleStylePolicy.MIN_CONTRAST_SEMI,
        )
        assertTrue(semiAtLimit is SubtitleStyleState.StyleApplied)
    }

    @Test
    fun `boundary_densityUpper4_0_isAccepted`() {
        // pin: SubtitleStyleMachine.kt:139-140 密度 > 4 才拒绝；SubtitleStyleState.kt:66 上界 4.0 含端点。
        // 大档 22sp × 密度 4.0 = 88px（四舍五入取整）。
        val state = machine.convert(SubtitleFontTier.LARGE, 4.0)
        assertEquals(88, (state as SubtitleStyleState.Converted).pixelSizePx)
    }

    @Test
    fun `reject_unknownFontTier_keepsPreviousStyle`() {
        // pin: SubtitleStyleMachine.kt:57-61 字号档表未命中 → UnknownFontTier；:58-60 保留拒绝前组合。
        val prior = machine.configure(
            fontName = "MEDIUM",
            backdropName = "OUTLINE",
            colorToken = "text-accent",
            density = 1.0,
            measuredContrast = 3.5,
        )
        val priorStyle = applied(prior).style

        val state = machine.configure(
            fontName = "HUGE",
            backdropName = "OUTLINE",
            colorToken = "text-accent",
            density = 1.0,
            measuredContrast = 3.5,
            previous = priorStyle,
        )

        val reason = rejected(state).reason
        assertTrue(reason is StyleRejectReason.UnknownFontTier)
        assertEquals("HUGE", (reason as StyleRejectReason.UnknownFontTier).requested)
        assertEquals(priorStyle, rejected(state).previous)
    }

    @Test
    fun `reject_unknownBackdropTier_rejected`() {
        // pin: SubtitleStyleMachine.kt:62-66 衬托档表未命中 → UnknownBackdropTier。
        val state = machine.configure(
            fontName = "MEDIUM",
            backdropName = "SHADOW",
            colorToken = "text-primary",
            density = 1.0,
            measuredContrast = 5.0,
        )

        val reason = rejected(state).reason
        assertTrue(reason is StyleRejectReason.UnknownBackdropTier)
        assertEquals("SHADOW", (reason as StyleRejectReason.UnknownBackdropTier).requested)
    }

    @Test
    fun `reject_illegalColorKey_rejected`() {
        // pin: SubtitleStyleMachine.kt:67-71 规格色板未登记键名 → IllegalColorKey。
        val state = machine.configure(
            fontName = "MEDIUM",
            backdropName = "NONE",
            colorToken = "neon-green",
            density = 1.0,
            measuredContrast = 5.0,
        )

        val reason = rejected(state).reason
        assertTrue(reason is StyleRejectReason.IllegalColorKey)
        assertEquals("neon-green", (reason as StyleRejectReason.IllegalColorKey).requested)
    }

    @Test
    fun `reject_zeroNegativeAndAboveLimitDensity`() {
        // pin: SubtitleStyleMachine.kt:137-138 density <= 0 非法；:139-140 density > 4 非法；:72-78 落 IllegalDensity。
        val zero = machine.configure(
            fontName = "MEDIUM", backdropName = "NONE", colorToken = "text-primary",
            density = 0.0, measuredContrast = 5.0,
        )
        assertTrue(rejected(zero).reason is StyleRejectReason.IllegalDensity)

        val negative = machine.configure(
            fontName = "MEDIUM", backdropName = "NONE", colorToken = "text-primary",
            density = -0.5, measuredContrast = 5.0,
        )
        assertTrue(rejected(negative).reason is StyleRejectReason.IllegalDensity)

        val above = machine.configure(
            fontName = "MEDIUM", backdropName = "NONE", colorToken = "text-primary",
            density = 4.1, measuredContrast = 5.0,
        )
        assertTrue(rejected(above).reason is StyleRejectReason.IllegalDensity)
    }

    @Test
    fun `reject_nonFiniteAndNegativeContrast`() {
        // pin: SubtitleStyleMachine.kt:79-87 非有限值或负对比比 → NonFiniteContrast。
        val nan = machine.configure(
            fontName = "MEDIUM", backdropName = "NONE", colorToken = "text-primary",
            density = 1.0, measuredContrast = Double.NaN,
        )
        assertTrue(rejected(nan).reason is StyleRejectReason.NonFiniteContrast)

        val negative = machine.configure(
            fontName = "MEDIUM", backdropName = "NONE", colorToken = "text-primary",
            density = 1.0, measuredContrast = -1.0,
        )
        assertTrue(rejected(negative).reason is StyleRejectReason.NonFiniteContrast)
    }

    @Test
    fun `insufficientContrast_carriesSuggestionNotApplied`() {
        // pin: SubtitleStyleMachine.kt:95-100 对比不足落 InsufficientContrast（带建议，不静默应用）；
        // :157-158 无衬托建议半透明底；:162 非大档同时建议升一档。
        val state = machine.configure(
            fontName = "SMALL",
            backdropName = "NONE",
            colorToken = "text-tertiary",
            density = 1.0,
            measuredContrast = 2.0,
        )

        assertFalse(state is SubtitleStyleState.StyleApplied)
        val bad = insufficient(state)
        assertEquals(2.0, bad.measuredRatio, 0.0)
        assertEquals(SubtitleStylePolicy.MIN_CONTRAST_NONE, bad.requiredRatio, 0.0)
        assertEquals(SubtitleBackdropTier.SEMI_TRANSPARENT, bad.suggestion.backdrop)
        assertEquals(SubtitleFontTier.MEDIUM, bad.suggestion.font)
    }

    @Test
    fun `upperLimit_largestFont_noBiggerFontSuggestion`() {
        // pin: SubtitleStyleMachine.kt:162 已是大档 nextLarger 返回 null；:167 不再追加放大字号建议。
        val state = machine.configure(
            fontName = "LARGE",
            backdropName = "OUTLINE",
            colorToken = "text-tertiary",
            density = 1.0,
            measuredContrast = 2.0,
        )

        assertNull(insufficient(state).suggestion.font)
    }

    @Test
    fun `reduceDispatch_convertMatchesDirectConvert`() {
        // pin: SubtitleStyleMachine.kt:34 ConvertFontSize 事件分发到 convert；:107-115 直调换算完成态。
        val direct = machine.convert(SubtitleFontTier.MEDIUM, 2.0)
        val viaEvent = machine.reduce(
            SubtitleStyleState.Converted(SubtitleFontTier.MEDIUM, 18),
            SubtitleStyleEvent.ConvertFontSize(SubtitleFontTier.MEDIUM, 2.0),
        )
        assertEquals(direct, viaEvent)
    }

    @Test
    fun `idempotent_sameConfigureTwiceEqual`() {
        // pin: SubtitleStyleMachine.kt:89-101 纯函数：同一输入多次裁决必得同一结果。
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
}
