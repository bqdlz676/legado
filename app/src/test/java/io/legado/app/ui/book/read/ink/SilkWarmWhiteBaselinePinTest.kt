package io.legado.app.ui.book.read.ink

import io.legado.app.ui.components.ComponentPalette
import io.legado.app.ui.components.ReaderColorPresets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

/**
 * 绢帛暖白（SILK_WARM_WHITE）亮档 · 双注册表对账与观感基线钉值（纯 JVM，不碰 Android / Compose）。
 *
 * 〔为什么单独钉这套值〕
 * 夜档已有 [NightPaperTest] 钉住 derive == X63 注册表 == X81 token 三处等值；青灯石青已有
 * [LampStoneBlueBaselinePinTest] 钉住两侧等值与对比度。绢帛暖白在两处各有一套取值：X63
 * [D20ThemePresets.SILK_WARM_WHITE] 绑定宣纸素白皮肤槽位，X81 [ReaderColorPresets.SILK_WARM_WHITE]
 * 一度内联手挑暖白字面量，两侧分叉无人对账。本件把这套也钉死：两侧四值逐字等值 + 注册表基线 hex
 * + WCAG 对比度门槛。任何人把某一侧改回手挑 hex、改了皮肤槽位取值、或拆掉转发链路，这里立刻红。
 *
 * 〔基线出处，不是随手取样〕
 * 真源为 X63 注册表，其四值取自内置皮肤 `BuiltinSkins.ricePaperPure` 色板槽：
 * 纸 `paperBase #F6F1E6`、墨 `textPrimary #221D15`、金 `gold1 #A8823C`、次阶 `textSecondary #554C3D`。
 * X81 token 只按 id 转发注册表四值，不另造色值；深金变体取组件层共享深金
 * [ComponentPalette.BRAND_GOLD_DEEP] `#7A5E1E`，不是第二套金。
 * 对比度按 WCAG 2.1 相对亮度实算：墨 / 纸 14.86、次阶 / 纸 7.50、金 / 纸 3.15。
 *
 * 〔门槛口径〕正文墨 AAA 7.0、次阶 AA 4.5、金饰非文本 AA 3.0（金饰只作描边 / 辉光，不排正文）。
 */
class SilkWarmWhiteBaselinePinTest {

    /** 基线：注册表纸色 `#F6F1E6`（宣纸素白 paperBase）。 */
    private val baselinePaper = 0xFFF6F1E6L

    /** 基线：注册表正文墨色 `#221D15`（宣纸素白 textPrimary）。 */
    private val baselineInk = 0xFF221D15L

    /** 基线：注册表金饰 `#A8823C`（宣纸素白 gold1）。 */
    private val baselineGold = 0xFFA8823CL

    /** 基线：注册表次阶 `#554C3D`（宣纸素白 textSecondary）。 */
    private val baselineMuted = 0xFF554C3DL

    private val x63 get() = D20ThemePresets.SILK_WARM_WHITE
    private val x81 get() = ReaderColorPresets.SILK_WARM_WHITE

    @Test
    fun `两侧注册表绢帛暖白四值逐字等值`() {
        // 转发链路被拆掉、或某一侧改回手挑 hex，两侧立刻分叉，本断言红。
        assertEquals("X63 / X81 纸色分叉", x63.paper, x81.paper)
        assertEquals("X63 / X81 墨色分叉", x63.ink, x81.ink)
        assertEquals("X63 / X81 金饰分叉", x63.gold, x81.gold)
        assertEquals("X63 / X81 次阶分叉", x63.muted, x81.muted)
        assertEquals("X63 / X81 明暗档标记分叉", x63.isDark, x81.isDark)
        assertEquals("两侧预设 id 不一致", x63.id, x81.id)
        assertEquals("两侧展示名不一致", x63.label, x81.label)
    }

    @Test
    fun `纸色钉值 F6F1E6`() {
        assertEquals("注册表纸色被改动；这是观感基线，改色须先回视觉线对账", baselinePaper, x63.paper)
        assertEquals("X81 纸色未跟随注册表", baselinePaper, x81.paper)
    }

    @Test
    fun `正文墨色钉值 221D15`() {
        assertEquals("注册表墨色被改动；这是观感基线，改色须先回视觉线对账", baselineInk, x63.ink)
        assertEquals("X81 墨色未跟随注册表", baselineInk, x81.ink)
    }

    @Test
    fun `次阶色钉值 554C3D`() {
        assertEquals("注册表次阶被改动；这是观感基线", baselineMuted, x63.muted)
        assertEquals("X81 次阶未跟随注册表", baselineMuted, x81.muted)
    }

    @Test
    fun `金饰钉值 A8823C`() {
        assertEquals("注册表金饰被改动；这是观感基线", baselineGold, x63.gold)
        assertEquals("X81 金饰未跟随注册表", baselineGold, x81.gold)
    }

    @Test
    fun `正文墨对纸对比度钉在 14_86 上下 0_05 且过 7_0 门槛`() {
        val ratio = contrast(x63.ink, x63.paper)
        assertEquals("墨 / 纸对比偏离基线 14.86:1（±0.05），纸或墨明度被微调", 14.86, ratio, 0.05)
        assertTrue("正文墨对纸底应 ≥ 7:1，实际 $ratio", ratio >= 7.0)
    }

    @Test
    fun `次阶对纸对比度钉在 7_50 上下 0_05 且过 4_5 门槛`() {
        val ratio = contrast(x63.muted, x63.paper)
        assertEquals("次阶 / 纸对比偏离基线 7.50:1（±0.05）", 7.50, ratio, 0.05)
        assertTrue("次阶文字对纸底应 ≥ 4.5:1，实际 $ratio", ratio >= 4.5)
    }

    @Test
    fun `金饰对纸对比度钉在 3_15 上下 0_05 且过非文本 3_0 门槛`() {
        val ratio = contrast(x63.gold, x63.paper)
        assertEquals("金饰 / 纸对比偏离基线 3.15:1（±0.05）", 3.15, ratio, 0.05)
        assertTrue("金饰（非文本 AA）对纸底应 ≥ 3.0:1，实际 $ratio", ratio >= 3.0)
    }

    @Test
    fun `深金变体取共享深金 token 不另造副本`() {
        assertEquals("深金变体应与 ComponentPalette.BRAND_GOLD_DEEP 逐值一致",
            ComponentPalette.BRAND_GOLD_DEEP, x81.goldDeep)
    }

    @Test
    fun `绢帛暖白是亮档 isDark 为 false`() {
        assertTrue("亮档预设 isDark 必须为 false", !x63.isDark)
        assertTrue("X81 明暗标记应与注册表一致", !x81.isDark)
    }

    // ── 测试内自带 WCAG 参考实现：不引用被测件私有函数，避免「用被测代码验证被测代码」 ──

    private fun channel(c: Long): Double {
        val v = c / 255.0
        return if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
    }

    private fun luminance(argb: Long): Double {
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        return 0.2126 * channel(r) + 0.7152 * channel(g) + 0.0722 * channel(b)
    }

    private fun contrast(a: Long, b: Long): Double {
        val la = luminance(a)
        val lb = luminance(b)
        val hi = maxOf(la, lb)
        val lo = minOf(la, lb)
        return ((hi + 0.05) / (lo + 0.05)).coerceIn(1.0, 21.0)
    }
}
