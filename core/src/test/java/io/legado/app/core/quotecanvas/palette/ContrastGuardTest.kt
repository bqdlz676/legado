package io.legado.app.core.quotecanvas.palette

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 配色派生与对比度测试：覆盖同 seed 同结果、对比度达标、端点收敛、四预设值。
 * 仅用 JUnit Assert；颜色全部为纯 Int ARGB 数值。
 */
class ContrastGuardTest {

    @Test
    fun `同 seed 深底派生结果确定性一致`() {
        val a = PaletteDerive.derive(7, dark = true)
        val b = PaletteDerive.derive(7, dark = true)
        assertEquals(a.bg, b.bg)
        assertEquals(a.fg, b.fg)
        assertEquals(a.accent, b.accent)
    }

    @Test
    fun `同 seed 浅底派生结果确定性一致`() {
        val a = PaletteDerive.derive(123, dark = false)
        val b = PaletteDerive.derive(123, dark = false)
        assertEquals(a, b)
    }

    @Test
    fun `深底与浅底派生配色互不相同`() {
        val dark = PaletteDerive.derive(9, dark = true)
        val light = PaletteDerive.derive(9, dark = false)
        assertNotEquals(dark.bg, light.bg)
        assertNotEquals(dark.fg, light.fg)
    }

    @Test
    fun `对比度比值不低于 1`() {
        val p = PaletteDerive.derive(5, dark = true)
        assertTrue(p.contrastRatio() >= 1f)
    }

    @Test
    fun `已达标配色原样返回`() {
        val p = Palette(
            bg = 0xFFFFFFFF.toInt(),
            fg = 0xFF111111.toInt(),
            accent = 0xFFB8860B.toInt()
        )
        val guarded = ContrastGuard.ensure(p)
        assertEquals(p.fg, guarded.fg)
        assertTrue(guarded.contrastRatio() >= 4.5f)
    }

    @Test
    fun `未达标配色被回调到达标`() {
        val p = Palette(
            bg = 0xFFFFFFFF.toInt(),
            fg = 0xFFFFFFFF.toInt(),
            accent = 0xFFB8860B.toInt()
        )
        val guarded = ContrastGuard.ensure(p)
        assertTrue(guarded.contrastRatio() >= 4.5f)
        assertNotEquals(p.fg, guarded.fg)
    }

    @Test
    fun `浅底白字回调到黑字端点附近`() {
        val p = Palette(
            bg = 0xFFFFFFFF.toInt(),
            fg = 0xFFFFFFFF.toInt(),
            accent = 0xFFB8860B.toInt()
        )
        val guarded = ContrastGuard.ensure(p)
        val (_, _, l) = rgbToHsl(guarded.fg)
        assertTrue(l <= 0.15f)
        assertTrue(guarded.contrastRatio() >= 4.5f)
    }

    @Test
    fun `四套预设对比度均达标`() {
        PalettePreset.values().forEach { preset ->
            val p = ContrastGuard.ensure(PalettePreset.toPalette(preset))
            assertTrue("${preset.name} 对比度应达标", p.contrastRatio() >= 4.5f)
        }
    }

    @Test
    fun `纸本预设色值固定`() {
        val p = PalettePreset.toPalette(PalettePreset.PAPER)
        assertEquals(0xFFF7F1E3.toInt(), p.bg)
        assertEquals(0xFF2B2620.toInt(), p.fg)
        assertEquals(0xFFB8860B.toInt(), p.accent)
    }

    @Test
    fun `墨色预设色值固定`() {
        val p = PalettePreset.toPalette(PalettePreset.INK)
        assertEquals(0xFF1A1A1A.toInt(), p.bg)
        assertEquals(0xFFF2EDE4.toInt(), p.fg)
    }

    @Test
    fun `鎏金预设色值固定`() {
        val p = PalettePreset.toPalette(PalettePreset.GOLD)
        assertEquals(0xFF2A1F0E.toInt(), p.bg)
        assertEquals(0xFFD4AF37.toInt(), p.accent)
    }

    @Test
    fun `夜读预设色值固定`() {
        val p = PalettePreset.toPalette(PalettePreset.NIGHT)
        assertEquals(0xFF0E1420.toInt(), p.bg)
        assertEquals(0xFF7FA8D9.toInt(), p.accent)
    }

    @Test
    fun `派生点缀色不为透明黑`() {
        val p = PaletteDerive.derive(42, dark = false)
        assertTrue(p.accent != 0)
        assertTrue(p.bg != 0)
        assertTrue(p.fg != 0)
    }
}
