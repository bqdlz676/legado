package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [InkBandColor] 纯 JVM 单测。
 *
 * 依赖口径：被测算术全部落在 Int 位运算核心（`*Int` 系列），不依赖
 * `androidx.compose.ui.graphics.Color`；Color 薄包装在纯 JVM 测试里不可用，
 * 故本件只测 Int 版，Color 版行为与之一一对应（入参 Int → 出参 Int 包装）。
 *
 * 预置 7 色取自 `HighlightStyles.presets`（origin/bc-1210 `HighlightStyles.kt:8-25`）：
 *  1 `0x80FFF176` 黄（填充）  2 `0x804FC3F7` 蓝 ROUNDED（填充）  3 `0x8069F0AE` 绿 HALF（填充）
 *  4 `0xFFE53935` 波浪线（无填充） 5 `0xFF1E88E5` 实线+粗（无填充）
 *  6 `0xFF9E9E9E` 删除线（无填充） 7 `0xFFE53935` 着重号（无填充）
 */
class InkBandColorTest {

    private val presets: List<Pair<String, Int>> = listOf(
        "1 黄" to 0x80FFF176.toInt(),
        "2 蓝" to 0x804FC3F7.toInt(),
        "3 绿" to 0x8069F0AE.toInt(),
        "4 波红" to 0xFFE53935.toInt(),
        "5 线蓝" to 0xFF1E88E5.toInt(),
        "6 删灰" to 0xFF9E9E9E.toInt(),
        "7 重红" to 0xFFE53935.toInt(),
    )

    // ───────────────────── WCAG 相对亮度 ─────────────────────

    @Test
    fun `黑相对亮度为 0`() {
        assertEquals(0.0, relativeLuminanceInt(0xFF000000.toInt()), 1e-9)
    }

    @Test
    fun `白相对亮度为 1`() {
        assertEquals(1.0, relativeLuminanceInt(0xFFFFFFFF.toInt()), 1e-9)
    }

    @Test
    fun `中灰亮度落在 0 到 1 之间且约 0 21`() {
        val l = relativeLuminanceInt(0xFF7F7F7F.toInt())
        assertTrue("中灰亮度=$l 应在 [0.21, 0.22]", l in 0.21..0.22)
    }

    // ───────────────────── WCAG 对比度 ─────────────────────

    @Test
    fun `黑白对比度为 21 比 1`() {
        assertEquals(21.0, contrastRatioInt(0xFF000000.toInt(), 0xFFFFFFFF.toInt()), 0.01)
    }

    @Test
    fun `对比度对称 交换入参结果不变`() {
        val a = 0x80FFF176.toInt()
        val b = BG_PAGE_DARK
        assertEquals(contrastRatioInt(a, b), contrastRatioInt(b, a), 1e-12)
    }

    @Test
    fun `对比度下界为 1 同色为 1`() {
        val c = 0xFF5C4F3A.toInt()
        assertEquals(1.0, contrastRatioInt(c, c), 1e-12)
        assertTrue(contrastRatioInt(0xFF1A1410.toInt(), BG_PAGE_LIGHT) >= 1.0)
    }

    @Test
    fun `黄带叠夜纸复合底对浅字仍不达正文 4 5`() {
        // 黄带 0x80 叠 derive 夜纸（BG_PAGE_DARK），浅字取 derive 夜墨；黄带不承担正文，
        // 复合底浅字对比仍低于正文 AA 4.5（旧手挑底基线 3.08，换 derive 夜纸后基线随真源复算）。
        val composite = compositeOverInt(0x80FFF176.toInt(), BG_PAGE_DARK)
        val ratio = contrastRatioInt(composite, TEXT_PRIMARY_DARK)
        assertTrue("黄带复合底浅字对比=$ratio 应 <4.5", ratio < 4.5)
    }

    // ───────────────────── LIGHT 分支 ─────────────────────

    @Test
    fun `LIGHT 分支原色直出 7 个预置均不变`() {
        presets.forEach { (_, fill) ->
            assertEquals(fill, bandColorOnInt(PageTone.LIGHT, fill))
        }
    }

    // ───────────────────── DARK 分支 ─────────────────────

    @Test
    fun `DARK 三个填充带对浅字复合对比均达 4 5`() {
        val bands = presets.take(3)
        bands.forEach { (name, fill) ->
            val band = bandColorOnInt(PageTone.DARK, fill)
            val composite = compositeOverInt(band, BG_PAGE_DARK)
            val ratio = contrastRatioInt(composite, TEXT_PRIMARY_DARK)
            assertTrue("$name DARK 浅字/复合对比=$ratio 应 ≥4.5", ratio >= 4.5)
        }
    }

    @Test
    fun `DARK 三个填充带对暗底实色对比均达 1 4`() {
        presets.take(3).forEach { (name, fill) ->
            val band = bandColorOnInt(PageTone.DARK, fill)
            val ratio = contrastRatioInt(band, BG_PAGE_DARK)
            assertTrue("$name DARK 带/暗底对比=$ratio 应 ≥1.4", ratio >= 1.4)
        }
    }

    @Test
    fun `DARK 三个填充带的输出色与真值表一致`() {
        // 混色目标底为 derive 夜纸（BG_PAGE_DARK）；m=0.25、alpha=0x66，逐通道 (1−m)·fill + m·bg。
        val expected = mapOf(
            0x80FFF176.toInt() to 0x66C6BA5B,
            0x804FC3F7.toInt() to 0x664297BB,
            0x8069F0AE.toInt() to 0x6656B985, // G 通道按 0.75·240+0.25·20=185=0xB9（原写 0x95 手算错）
        )
        expected.forEach { (fill, out) ->
            assertEquals(out, bandColorOnInt(PageTone.DARK, fill))
        }
    }

    @Test
    fun `DARK 装饰色无填充语义 仅校验不落透明`() {
        // 预置 4–7 为装饰线（fill 通道无底色），本纯函数不消费装饰字段；
        // 这里只断言 DARK 分支不抛异常、alpha 取 DARK_BAND_ALPHA，线色本身的可见度见方案.md §3 备注。
        presets.drop(3).forEach { (_, fill) ->
            val band = bandColorOnInt(PageTone.DARK, fill)
            assertEquals(DARK_BAND_ALPHA, channelA(band))
        }
    }

    // ───────────────────── 烛光分支 ─────────────────────

    @Test
    fun `烛光态红分量不减蓝分量不增 7 色全过`() {
        presets.forEach { (name, fill) ->
            val out = bandColorCandleInt(fill)
            val r0 = channelR(fill)
            val b0 = channelB(fill)
            assertTrue("$name 红 ${channelR(out)} 应 ≥ $r0", channelR(out) >= r0)
            assertTrue("$name 蓝 ${channelB(out)} 应 ≤ $b0", channelB(out) <= b0)
        }
    }

    @Test
    fun `烛光态透明度为 0x66`() {
        presets.forEach { (_, fill) ->
            assertEquals(CANDLE_BAND_ALPHA, channelA(bandColorCandleInt(fill)))
        }
    }

    @Test
    fun `烛光黄带与真值表一致`() {
        assertEquals(0x66FFE36E, bandColorCandleInt(0x80FFF176.toInt()))
    }

    // ───────────────────── 空填充透传 ─────────────────────

    @Test
    fun `零填充在 LIGHT DARK 烛光三路均透传 0`() {
        assertEquals(0, bandColorOnInt(PageTone.LIGHT, 0))
        assertEquals(0, bandColorOnInt(PageTone.DARK, 0))
        assertEquals(0, bandColorCandleInt(0))
    }
}
