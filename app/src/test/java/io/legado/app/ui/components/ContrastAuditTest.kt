package io.legado.app.ui.components

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

/**
 * R60 WCAG 2.1 对比度审计钉桩（纯 JVM，不依赖 Android 资源 / Compose 运行时）。
 *
 * 〔为什么有这个测试〕落文 token 体系的可读性必须可量化：任何后续调色若把正文 / 次级 /
 * 变体色压到阈值以下，本测试直接 FAIL，拦住“凭感觉调色”。公式与 WCAG 2.1 相对亮度口径
 * 一致：sRGB 通道先线性化，再按 0.2126 / 0.7152 / 0.0722 加权求相对亮度，对比度
 * `(L_light + 0.05) / (L_dark + 0.05)`。半透明前景 / 遮罩先按 alpha 与参考底色合成等效
 * 不透明色，再算亮度（不拿 alpha 值糊）。
 *
 * 〔阈值口径〕
 *  - 正文 / 按钮文字（常规字重）：AA ≥ 4.5:1；
 *  - 次级信息 / 辅助文字 / 图标 / 金饰图形：AA ≥ 3.0:1；
 *  - 纯装饰分隔线 / 辉光 / 投影：不设文字门槛，不在本测试钉桩。
 *
 * 〔背板口径〕遮罩 / 茶玻类半透层只在其真实暗色背板（夜读底 / 视频帧参考暗底）上钉桩；
 * 叠在浅纸底上的合成值仅用于回执审计，不在此断言，避免把深色浮层误判成浅底文字。
 *
 * 〔不变量〕12 档主 token 冻结值由 [ComponentPaletteTest] 逐值钉住；本测试只钉对比度，
 * 不重复断言 hex 原值。R60 新增的两个变体 [ComponentPalette.TEXT_TERTIARY_READABLE] /
 * [ComponentPalette.BRAND_GOLD_DEEP] 在本测试中对账达标。
 */
class ContrastAuditTest {

    // ── WCAG 2.1 相对亮度 / 对比度纯函数（自实现，与 ReaderColorPresetTokens 同口径） ──

    private fun channel(argb: Long, shift: Int): Double =
        ((argb ushr shift) and 0xFF) / 255.0

    private fun linearize(c: Double): Double =
        if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)

    private fun luminance(argb: Long): Double {
        val r = channel(argb, 16)
        val g = channel(argb, 8)
        val b = channel(argb, 0)
        return 0.2126 * linearize(r) + 0.7152 * linearize(g) + 0.0722 * linearize(b)
    }

    private fun contrast(fg: Long, bg: Long): Double {
        val light = maxOf(luminance(fg), luminance(bg))
        val dark = minOf(luminance(fg), luminance(bg))
        return (light + 0.05) / (dark + 0.05)
    }

    /** alpha 合成：把半透明 [fg] 叠在不透明 [bg] 上，返回等效不透明 ARGB。 */
    private fun compose(fg: Long, bg: Long): Long {
        val a = ((fg ushr 24) and 0xFF) / 255.0
        fun ch(x: Long, shift: Int) = ((x ushr shift) and 0xFF).toDouble()
        val r = Math.round(a * ch(fg, 16) + (1 - a) * ch(bg, 16))
        val g = Math.round(a * ch(fg, 8) + (1 - a) * ch(bg, 8))
        val b = Math.round(a * ch(fg, 0) + (1 - a) * ch(bg, 0))
        return 0xFF000000L or (r shl 16) or (g shl 8) or b
    }

    private fun assertAtLeast(label: String, fg: Long, bg: Long, threshold: Double) {
        val ratio = contrast(fg, bg)
        assertTrue(
            "$label 对比度 ${"%.2f".format(ratio)} 低于 AA 门槛 $threshold",
            ratio >= threshold,
        )
    }

    // 契约四色回源 core `CardCommandBuilder`（此处仅做亮度对账，不引 core 类型）。
    private companion object {
        const val CONTRACT_PAPER: Long = 0xFFF7F1E3L
        const val CONTRACT_INK: Long = 0xFF2B2620L
        const val CONTRACT_MUTED: Long = 0xFF6E6355L
        const val CONTRACT_GOLD: Long = 0xFFB8893BL
        const val CREAM: Long = 0xFFF7F1E6L
    }

    // ── 浅纸 / 绢帛面：正文与次级（主 token 冻结档回归钉桩） ──

    @Test
    fun `正文墨色在纸底与绢帛面达正文 AA 4_5`() {
        assertAtLeast("正文/纸底", ComponentPalette.TEXT_PRIMARY, ComponentPalette.BG_PAGE, 4.5)
        assertAtLeast("正文/绢帛面", ComponentPalette.TEXT_PRIMARY, ComponentPalette.BG_SURFACE, 4.5)
    }

    @Test
    fun `次级茶褐在纸底与绢帛面达次级 AA 3_0`() {
        assertAtLeast("次级/纸底", ComponentPalette.TEXT_SECONDARY, ComponentPalette.BG_PAGE, 3.0)
        assertAtLeast("次级/绢帛面", ComponentPalette.TEXT_SECONDARY, ComponentPalette.BG_SURFACE, 3.0)
    }

    // ── R60 可读三级变体：替代不达标的主三级色，用于浅底真实三级文字 ──

    @Test
    fun `可读三级变体在纸底与绢帛面达次级 AA 3_0`() {
        assertAtLeast("可读三级/纸底", ComponentPalette.TEXT_TERTIARY_READABLE, ComponentPalette.BG_PAGE, 3.0)
        assertAtLeast("可读三级/绢帛面", ComponentPalette.TEXT_TERTIARY_READABLE, ComponentPalette.BG_SURFACE, 3.0)
    }

    // ── R60 加深金变体：浅底上金色文字 / 金饰图形达非文本 AA 3.0 ──

    @Test
    fun `加深金变体在纸底绢帛面与契约纸面上达非文本 AA 3_0`() {
        assertAtLeast("深金/纸底", ComponentPalette.BRAND_GOLD_DEEP, ComponentPalette.BG_PAGE, 3.0)
        assertAtLeast("深金/绢帛面", ComponentPalette.BRAND_GOLD_DEEP, ComponentPalette.BG_SURFACE, 3.0)
        assertAtLeast("深金/契约纸面", ComponentPalette.BRAND_GOLD_DEEP, CONTRACT_PAPER, 3.0)
    }

    // ── 金底文字： sanctioned 前景是深墨（KDoc“暖金底 + 墨字”），深墨/品牌金达正文 AA ──

    @Test
    fun `深墨在品牌金底上达正文 AA 4_5`() {
        assertAtLeast("深墨/品牌金", ComponentPalette.TEXT_PRIMARY, ComponentPalette.BRAND_GOLD, 4.5)
    }

    // ── 朱砂底符号：绢帛浅色对勾 / 符号达图标 AA 3.0 ──

    @Test
    fun `绢帛浅色在朱砂底上达图标 AA 3_0`() {
        assertAtLeast("浅色/朱砂", CREAM, ComponentPalette.TEXT_ACCENT, 3.0)
    }

    // ── 暗色背板：茶玻遮罩 / 夜读底上的浅字（只在真实暗色参考背板上钉桩） ──

    @Test
    fun `浅字在遮罩合成暗底与夜读底上达正文 AA 4_5`() {
        val overlayOverDark = compose(ComponentPalette.BG_OVERLAY, ComponentPalette.BG_PAGE_DARK)
        assertAtLeast("浅字/遮罩暗底", CREAM, overlayOverDark, 4.5)
        assertAtLeast("夜读浅字/夜读底", ComponentPalette.TEXT_PRIMARY_DARK, ComponentPalette.BG_PAGE_DARK, 4.5)
    }

    // ── 其余功能色图标 / 图形对账 ──

    @Test
    fun `石青与古铜在浅底上达图标 AA 3_0`() {
        assertAtLeast("石青/绢帛面", ComponentPalette.STONE_BLUE, ComponentPalette.BG_SURFACE, 3.0)
        assertAtLeast("古铜/纸底", ComponentPalette.BRAND_COPPER, ComponentPalette.BG_PAGE, 3.0)
    }

    // ── 契约四色（core 转发）纸面文字回归 ──

    @Test
    fun `契约正文与次阶在契约纸面上达各自门槛`() {
        assertAtLeast("契约墨/纸面", CONTRACT_INK, CONTRACT_PAPER, 4.5)
        assertAtLeast("契约次阶/纸面", CONTRACT_MUTED, CONTRACT_PAPER, 3.0)
    }

    // ── R78 界面层修回配对 ──
    // 〔背景〕R60 把“金底浅字 / 遮罩浅背板浅字”两类界面层用色错记成交接；R78 在组件调用处把前景
    // 改回 sanctioned 深色。下面钉桩修回后的新配对，防止后续调色又把浅前景压回金底 / 遮罩浅背板。

    @Test
    fun `深墨在遮罩合成浅纸与绢帛背板上达正文 AA 4_5`() {
        val overlayOverPaper = compose(ComponentPalette.BG_OVERLAY, ComponentPalette.BG_PAGE)
        val overlayOverSurface = compose(ComponentPalette.BG_OVERLAY, ComponentPalette.BG_SURFACE)
        assertAtLeast("深墨/遮罩浅纸", ComponentPalette.TEXT_PRIMARY, overlayOverPaper, 4.5)
        assertAtLeast("深墨/遮罩绢帛", ComponentPalette.TEXT_PRIMARY, overlayOverSurface, 4.5)
    }

    @Test
    fun `深墨在契约金底上达正文 AA 4_5`() {
        assertAtLeast("深墨/契约金", ComponentPalette.TEXT_PRIMARY, CONTRACT_GOLD, 4.5)
    }

    // ── 变体不变量：不得与主 token 撞值，两个变体互不相同 ──

    @Test
    fun `R60 变体与主 token 及彼此互不撞值`() {
        val mains = ComponentPalette.mainTokens.toSet()
        assertTrue("可读三级变体不得撞主 token", ComponentPalette.TEXT_TERTIARY_READABLE !in mains)
        assertTrue("加深金变体不得撞主 token", ComponentPalette.BRAND_GOLD_DEEP !in mains)
        assertTrue(
            "两个变体不得相同",
            ComponentPalette.TEXT_TERTIARY_READABLE != ComponentPalette.BRAND_GOLD_DEEP,
        )
        assertTrue("变体清单数量为 2", ComponentPalette.contrastVariants.size == 2)
    }
}
