package io.legado.app.ui.book.read.ink

import io.legado.app.ui.components.ComponentPalette
import io.legado.app.ui.components.ReaderColorPresets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

/**
 * 宣纸旧黄（AGED_XUAN_PAPER）· 旧黄外观钉值守卫（纯 JVM，不碰 Android / Compose）。
 *
 * 〔为什么本件不做两侧等值对账〕
 * 与绢帛暖白 / 青灯石青不同，旧黄档在 X63 注册表 [D20ThemePresets.AGED_XUAN_PAPER] 目前与绢帛
 * 共用宣纸素白皮肤槽，并没有独立旧黄纸色槽；X81 [ReaderColorPresets.AGED_XUAN_PAPER] 的手挑旧黄
 * 字面量是旧黄观感目前唯一在手的取值。两侧分叉是**有意保留**的过渡态：此时若把 X81 转发到 X63 素白槽，
 * 旧黄纸面会被改成素白、观感改丢。本件只钉住 X81 当前旧黄基线与对比度，防止旧黄外观被悄悄回退；
 * 待皮肤批次为旧黄单独立槽、X63 绑定该槽后，再按绢帛 / 青灯同口径做两侧等值对账（届时改写本件）。
 *
 * 〔当前基线出处（X81 手挑旧黄）〕
 * 纸 `#EFE2BD`、墨 `#352617`、金 `#9A7428`、次阶 `#6B5836`；深金变体 `#7A5E1E`
 * 取组件层共享深金 [ComponentPalette.BRAND_GOLD_DEEP]。对比度按 WCAG 2.1 相对亮度实算：
 * 墨 / 纸 11.30、次阶 / 纸 5.30、金 / 纸 3.32。
 *
 * 〔门槛口径〕正文墨 AAA 7.0、次阶 AA 4.5、金饰非文本 AA 3.0（金饰只作描边 / 辉光，不排正文）。
 */
class AgedXuanPaperBaselinePinTest {

    /** 基线：X81 旧黄纸色 `#EFE2BD`。 */
    private val baselinePaper = 0xFFEFE2BDL

    /** 基线：X81 旧黄正文墨色 `#352617`。 */
    private val baselineInk = 0xFF352617L

    /** 基线：X81 旧黄金饰 `#9A7428`。 */
    private val baselineGold = 0xFF9A7428L

    /** 基线：X81 旧黄次阶 `#6B5836`。 */
    private val baselineMuted = 0xFF6B5836L

    private val x63 get() = D20ThemePresets.AGED_XUAN_PAPER
    private val x81 get() = ReaderColorPresets.AGED_XUAN_PAPER

    @Test
    fun `X81 旧黄四值钉住当前手挑基线`() {
        // 旧黄纸面被改成素白或其它色值、或本档被误转成 X63 素白槽，本断言立刻红。
        assertEquals("X81 旧黄纸色被改动", baselinePaper, x81.paper)
        assertEquals("X81 旧黄墨色被改动", baselineInk, x81.ink)
        assertEquals("X81 旧黄金饰被改动", baselineGold, x81.gold)
        assertEquals("X81 旧黄次阶被改动", baselineMuted, x81.muted)
    }

    @Test
    fun `深金变体取共享深金 token 不另造副本`() {
        assertEquals("深金变体应与 ComponentPalette.BRAND_GOLD_DEEP 逐值一致",
            ComponentPalette.BRAND_GOLD_DEEP, x81.goldDeep)
    }

    @Test
    fun `正文墨对纸对比度钉在 11_30 上下 0_05 且过 7_0 门槛`() {
        val ratio = contrast(x81.ink, x81.paper)
        assertEquals("墨 / 纸对比偏离基线 11.30:1（±0.05）", 11.30, ratio, 0.05)
        assertTrue("正文墨对纸底应 ≥ 7:1，实际 $ratio", ratio >= 7.0)
    }

    @Test
    fun `次阶对纸对比度钉在 5_30 上下 0_05 且过 4_5 门槛`() {
        val ratio = contrast(x81.muted, x81.paper)
        assertEquals("次阶 / 纸对比偏离基线 5.30:1（±0.05）", 5.30, ratio, 0.05)
        assertTrue("次阶文字对纸底应 ≥ 4.5:1，实际 $ratio", ratio >= 4.5)
    }

    @Test
    fun `金饰对纸对比度钉在 3_32 上下 0_05 且过非文本 3_0 门槛`() {
        val ratio = contrast(x81.gold, x81.paper)
        assertEquals("金饰 / 纸对比偏离基线 3.32:1（±0.05）", 3.32, ratio, 0.05)
        assertTrue("金饰（非文本 AA）对纸底应 ≥ 3.0:1，实际 $ratio", ratio >= 3.0)
    }

    @Test
    fun `登记性 X63 旧黄档当前与绢帛共素白槽且纸面未跟旧黄`() {
        // 过渡态事实登记：X63 AGED 四值 == X63 SILK（共用 ricePaperPure 素白槽）；
        // 与 X81 旧黄纸面不同。若皮肤批次落地独立旧黄槽、X63 绑定该槽，本断言须随收口一并改写。
        assertEquals("X63 旧黄档当前应与绢帛共用素白皮肤槽（纸）",
            D20ThemePresets.SILK_WARM_WHITE.paper, x63.paper)
        assertEquals("X63 旧黄档墨色应随素白槽",
            D20ThemePresets.SILK_WARM_WHITE.ink, x63.ink)
        assertNotEquals("过渡态：X63 素白纸面与 X81 旧黄纸面不应相同（落地旧黄槽前禁止转发）",
            x63.paper, x81.paper)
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
