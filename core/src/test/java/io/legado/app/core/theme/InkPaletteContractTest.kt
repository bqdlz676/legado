package io.legado.app.core.theme

import io.legado.app.core.theme.InkPaletteContract.Contract
import io.legado.app.core.theme.InkPaletteContract.InkColorStop
import io.legado.app.core.theme.InkPaletteContract.InkPalette
import io.legado.app.core.theme.InkPaletteContract.InkPaletteOutcome
import io.legado.app.core.theme.InkPaletteContract.InkRole
import io.legado.app.core.theme.InkPaletteContract.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨色主题系统与配色派生契约单测（纯 JVM，不依赖 Android / Compose 运行时）。
 *
 * 锁定口径：默认种子派生八级；灰阶越次要越接近底色且对比单调；正文对比达标；基准不足时
 * 自动加深并标 Adjusted；明暗对偶保留种子色相而非通道取反；强调金独立于灰阶；换种子重算；
 * 非法种子 / 对比度越界 / 层级数 0 / 模式未知 / 非有限下限 / 端点仍反差不足各有独立边界态；
 * 同输入两次派生逐项相等；分隔线距底色最近。
 */
class InkPaletteContractTest {

    /** 基准种子：深墨偏冷，通道均在 0..255 合法区间。 */
    private val defaultSeed = Triple(32, 33, 36)

    private fun derive(
        seed: Triple<Int, Int, Int> = defaultSeed,
        mode: ThemeMode? = ThemeMode.LIGHT,
        minContrast: Double = Contract.DEFAULT_MIN_CONTRAST,
        tiers: Int = 5,
    ) = Contract.derive(seed, mode, minContrast, tiers)

    private fun requireDerived(o: InkPaletteOutcome): InkPaletteOutcome.Derived {
        assertEquals("应派生成功，实得 $o", true, o is InkPaletteOutcome.Derived); return o as InkPaletteOutcome.Derived
    }

    private fun requireAdjusted(o: InkPaletteOutcome): InkPaletteOutcome.Adjusted {
        assertEquals("应走加深调整，实得 $o", true, o is InkPaletteOutcome.Adjusted); return o as InkPaletteOutcome.Adjusted
    }

    private fun requireRejected(o: InkPaletteOutcome): InkPaletteOutcome.Rejected {
        assertEquals("应拒绝受理，实得 $o", true, o is InkPaletteOutcome.Rejected); return o as InkPaletteOutcome.Rejected
    }

    private fun requireInsufficientData(o: InkPaletteOutcome): InkPaletteOutcome.InsufficientData {
        assertEquals("应落数据不足态，实得 $o", true, o is InkPaletteOutcome.InsufficientData)
        return o as InkPaletteOutcome.InsufficientData
    }

    private fun stop(palette: InkPalette, role: InkRole): InkColorStop =
        palette.stops.first { it.role == role }

    @Test
    fun `default seed derives eight level stops`() {
        // 主路径：合法种子 + 亮色 + 默认下限，八级齐全、alpha 不透明、灰阶序列长度等于层级数。
        val palette = requireDerived(derive()).palette
        assertEquals("八级角色", InkRole.entries.size, palette.stops.size)
        assertEquals("灰阶序列层级数", 5, palette.grayRamp.size)
        palette.stops.forEach {
            assertEquals("alpha 必须不透明 0xFF", 0xFF, (it.argb ushr 24) and 0xFF)
            assertTrue("对比度落在 WCAG 区间 [1,21]", it.contrast in 1.0..21.0)
        }
    }

    @Test
    fun `gray ramp is monotonic toward background`() {
        // 单调：正文 → 标题 → 次要 → 弱化 → 分隔线，对底色对比度逐级不升。
        val palette = requireDerived(derive()).palette
        val order = listOf(InkRole.BODY, InkRole.TITLE, InkRole.SECONDARY, InkRole.WEAK, InkRole.DIVIDER)
        val contrasts = order.map { stop(palette, it).contrast }
        for (i in 1 until contrasts.size) {
            assertTrue("灰阶对比单调不升：${contrasts[i - 1]} ≥ ${contrasts[i]}",
                contrasts[i - 1] >= contrasts[i] - 1e-9)
        }
    }

    @Test
    fun `body contrast meets minimum threshold`() {
        // 正文可读性闸：默认 4.5:1 下限，正文对比不得低于下限（留 1e-9 浮点余量）。
        val body = stop(requireDerived(derive()).palette, InkRole.BODY)
        assertTrue("正文对比 ${body.contrast} 应 ≥ ${Contract.DEFAULT_MIN_CONTRAST}",
            body.contrast >= Contract.DEFAULT_MIN_CONTRAST - 1e-9)
    }

    @Test
    fun `insufficient contrast auto-deepens body`() {
        // 边界·加深：下限抬到 17:1，基准墨色（约 14.5:1）不够，正文自动加深并标 Adjusted。
        val adjusted = requireAdjusted(derive(minContrast = 17.0))
        assertEquals("调整项只有正文", 1, adjusted.adjusted.size)
        assertEquals("被调整角色为正文", InkRole.BODY, adjusted.adjusted.first().role)
        val body = stop(adjusted.palette, InkRole.BODY)
        assertTrue("加深后对比 ${body.contrast} 应 ≥ 17.0", body.contrast >= 17.0 - 1e-9)
        assertTrue("理由须说明加深方向", adjusted.reason.isNotEmpty())
    }

    @Test
    fun `light dark dual mapping preserves seed hue not channel complement`() {
        // 对偶：两模式明度轴互换两端，且都保留种子色相；不是 255 − c 的通道补色取反。
        val light = requireDerived(derive(mode = ThemeMode.LIGHT)).palette
        val dark = requireDerived(derive(mode = ThemeMode.DARK)).palette
        val lightBg = Contract.unpackArgb(light.backgroundArgb)
        val darkBg = Contract.unpackArgb(dark.backgroundArgb)
        val seedHue = Contract.hueDegrees(defaultSeed)
        assertTrue("亮色底色明度高于正文", Contract.relativeLuminance(lightBg) >
            Contract.relativeLuminance(Contract.unpackArgb(stop(light, InkRole.BODY).argb)))
        assertTrue("暗色底色明度低于正文", Contract.relativeLuminance(darkBg) <
            Contract.relativeLuminance(Contract.unpackArgb(stop(dark, InkRole.BODY).argb)))
        // 种子为近中性灰（低饱和），8-bit 回读对低饱和色的色相摆动大，按宽松容差比对。
        assertTrue("亮色底色保留种子色相", hueClose(Contract.hueDegrees(lightBg), seedHue, 20.0))
        assertTrue("暗色底色保留种子色相", hueClose(Contract.hueDegrees(darkBg), seedHue, 20.0))
    }

    @Test
    fun `accent gold independent of gray ramp`() {
        // 彩阶独立：强调金标 chromatic、取固定暖金色相，不与任何灰阶 stop 同色。
        val palette = requireDerived(derive()).palette
        val gold = stop(palette, InkRole.ACCENT_GOLD)
        assertEquals("强调金为彩阶", true, gold.chromatic)
        assertEquals("警示朱为彩阶", true, stop(palette, InkRole.WARN_VERMILION).chromatic)
        val goldHue = Contract.hueDegrees(Contract.unpackArgb(gold.argb))
        assertTrue("强调金色相 ≈ ${Contract.GOLD_HUE}°，实得 $goldHue", hueClose(goldHue, Contract.GOLD_HUE))
        val grayArgs = palette.stops.filter { !it.chromatic }.map { it.argb }
        assertTrue("强调金不与任何灰阶同色", gold.argb !in grayArgs)
        palette.stops.filter { !it.chromatic }.forEach { assertEquals("灰阶角色不标彩阶", false, it.chromatic) }
    }

    @Test
    fun `rederiving with another seed changes table`() {
        // 换种子即时重算：不同种子的正文与底色都应不同，不沿用上一份缓存表。
        val first = requireDerived(derive(seed = Triple(32, 33, 36))).palette
        val second = requireDerived(derive(seed = Triple(120, 60, 40))).palette
        assertTrue("换种子后正文变色", stop(first, InkRole.BODY).argb != stop(second, InkRole.BODY).argb)
        assertTrue("换种子后底色变色", first.backgroundArgb != second.backgroundArgb)
    }

    @Test
    fun `illegal seed color rejected`() {
        // 边界·非法种子：通道超出 0..255（300 / -1）不就近截断，直接 Rejected。
        requireRejected(derive(seed = Triple(300, 0, 0)))
        requireRejected(derive(seed = Triple(0, -1, 255)))
    }

    @Test
    fun `contrast floor out of range rejected`() {
        // 边界·对比下限越界：低于 1（无对比）与高于 21（WCAG 极值）都拒入，不夹取端点。
        requireRejected(derive(minContrast = 0.5))
        requireRejected(derive(minContrast = Contract.MAX_CONTRAST_RATIO + 1.0))
    }

    @Test
    fun `gray tier count zero rejected`() {
        // 边界·层级数 0：灰阶序列无条目可排；负值同属非正，一并拒入而不是按 1 兜底。
        requireRejected(derive(tiers = 0))
        requireRejected(derive(tiers = -3))
    }

    @Test
    fun `unknown mode rejected`() {
        // 边界·模式未知：null 不猜亮色 / 暗色默认值，交上层显式传入枚举。
        requireRejected(derive(mode = null))
    }

    @Test
    fun `deterministic same input derives identical table`() {
        // 确定性：同输入两次派生，八级 ARGB 与对比度逐项相等；内核不读时钟 / 平台随机源。
        val first = requireDerived(derive()).palette
        val second = requireDerived(derive()).palette
        first.stops.zip(second.stops).forEach { (a, b) ->
            assertEquals("角色一致", a.role, b.role)
            assertEquals("ARGB 逐位一致", a.argb, b.argb)
            assertEquals("对比度一致", a.contrast, b.contrast, 1e-9)
        }
        assertEquals("底色一致", first.backgroundArgb, second.backgroundArgb)
    }

    @Test
    fun `divider closest to background among gray roles`() {
        // 分隔线：灰阶五级中距底色欧氏距离最小，印证「越次要越接近底色」落到通道距离上。
        val palette = requireDerived(derive()).palette
        val dividerGap = Contract.contrastGap(stop(palette, InkRole.DIVIDER), palette.backgroundArgb)
        listOf(InkRole.BODY, InkRole.TITLE, InkRole.SECONDARY, InkRole.WEAK).forEach { role ->
            val gap = Contract.contrastGap(stop(palette, role), palette.backgroundArgb)
            assertTrue("分隔线距底色 ≤ $role（$dividerGap ≤ $gap）", dividerGap <= gap + 1e-9)
        }
    }

    @Test
    fun `non finite contrast floor yields insufficient data`() {
        // 边界·非有限：NaN / ±Infinity 无法参与亮度链计算，落 InsufficientData 而非 Rejected。
        requireInsufficientData(derive(minContrast = Double.NaN))
        requireInsufficientData(derive(minContrast = Double.POSITIVE_INFINITY))
    }

    @Test
    fun `insufficient contrast even at extreme rejected`() {
        // 边界·反差不足：要求 21:1 极值，加深到明度端点仍达不到，显式 Rejected 而不降级砍功能。
        requireRejected(derive(minContrast = Contract.MAX_CONTRAST_RATIO))
    }

    /** 色相短弧接近判定：容差 1°，绕过 360° / 0° 环接。 */
    private fun hueClose(a: Double, b: Double, tol: Double = 1.0): Boolean {
        val delta = Math.abs(((a - b + 540.0) % 360.0) - 180.0)
        return delta <= tol
    }
}
