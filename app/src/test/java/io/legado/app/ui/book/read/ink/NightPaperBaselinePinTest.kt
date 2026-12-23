package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 夜纸派生 · 观感基线钉值（纯 JVM，不碰 Android / Compose）。
 *
 * 〔为什么单独钉 hex，而不是只钉对比度门槛〕
 * 既有 [NightPaperTest] / [ContrastAuditTest] 只守门：正文 ≥7:1、次要 ≥4.5:1、强调 ≥3:1，
 * 以及「与日纸同色相」。这两条挡住了「看不见字」和「反色变另一个 App」，但挡不住算式被
 * 悄悄微调——比如抬 / 压一档明度、收紧饱和度后，对比度仍能过门槛，夜里那块纸的观感却已经
 * 跑偏，测试依然全绿。本件把派生结果钉成规格内的观感基线：四个色槽逐字等值，正文对比钉在
 * 实算值 15.15:1（±0.05 浮点误差）。任何人改了 derive 算式、或把派生回退成手挑 hex，
 * 这里立刻红。
 *
 * 〔基线出处，不是随手取样〕
 * 入参取阅读页日档单源：日纸 [dayPaper] `#F7F1E6`（ComponentPalette.BG_PAGE）、
 * 正文墨 [dayInk] `#1A1410`（TEXT_PRIMARY）、强调提示 [accentHint] `#D4A54A`
 * （BRAND_GOLD 暖金；夜档强调沿用日档品牌金色相抬亮，不反相）。
 * 派生实算基线见 `scratch/wt-restore/docs/审计-零引用清理误删-20261215.md` §六：
 * 纸 `#1B1408`、墨 `#EEE9E5`、次要 `#A38775`、强调 `#D4A549`；
 * 墨 / 纸 15.15:1、次要 / 纸 5.46:1、强调 / 纸 8.07:1。
 * 数值是按 NightPaper 的 HSL + 二分抬明度算式复刻实算，不是视觉线随手挑的样。
 */
class NightPaperBaselinePinTest {

    /** 日纸宣纸底（BG_PAGE）。 */
    private val dayPaper = 0xFFF7F1E6L

    /** 日纸正文墨色（TEXT_PRIMARY）。 */
    private val dayInk = 0xFF1A1410L

    /** 强调提示色：品牌暖金（BRAND_GOLD），夜档保留此色相抬亮。 */
    private val accentHint = 0xFFD4A54AL

    /** 基线：夜纸底色 `#1B1408`（同日纸色相、明度压到 0.07）。 */
    private val baselinePaper = 0xFF1B1408L

    /** 基线：夜纸正文墨色 `#EEE9E5`（对夜纸近白暖墨）。 */
    private val baselineInk = 0xFFEEE9E5L

    /** 基线：夜纸次要文字 `#A38775`（同墨色相、明度低于正文）。 */
    private val baselineSecondary = 0xFFA38775L

    /** 基线：夜纸强调色 `#D4A549`（暖金色相抬亮到夜纸可读档）。 */
    private val baselineAccent = 0xFFD4A549L

    private fun derive() = NightPaper.derive(dayPaper, dayInk, accentHint)

    @Test
    fun `夜纸底色钉值 1B1408`() {
        assertEquals("夜纸纸底被改动；这是规格观感基线，改色须先回视觉线对账", baselinePaper, derive().paper)
    }

    @Test
    fun `夜纸正文墨色钉值 EEE9E5`() {
        assertEquals("夜纸正文墨色被改动；这是规格观感基线，改色须先回视觉线对账", baselineInk, derive().ink)
    }

    @Test
    fun `正文对夜纸对比度钉在 15_15 上下 0_05`() {
        val palette = derive()
        val ratio = NightPaper.contrastRatio(palette.ink, palette.paper)
        assertEquals("正文 / 夜纸对比偏离基线 15.15:1（±0.05），纸或墨的明度被微调", 15.15, ratio, 0.05)
    }

    @Test
    fun `次要文字钉值 A38775 且对比不低于 5_4`() {
        val palette = derive()
        assertEquals("次要文字被改动；这是规格观感基线", baselineSecondary, palette.secondary)
        val ratio = NightPaper.contrastRatio(palette.secondary, palette.paper)
        assertTrue("次要文字对比 $ratio 低于基线 5.4:1", ratio >= 5.4)
    }

    @Test
    fun `强调色钉值 D4A549 且对比不低于 8_0`() {
        val palette = derive()
        assertEquals("强调色被改动；这是规格观感基线", baselineAccent, palette.accent)
        val ratio = NightPaper.contrastRatio(palette.accent, palette.paper)
        assertTrue("强调色对比 $ratio 低于基线 8.0:1", ratio >= 8.0)
    }
}
