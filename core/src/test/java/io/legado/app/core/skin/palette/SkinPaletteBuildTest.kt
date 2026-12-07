package io.legado.app.core.skin.palette

import io.legado.app.core.skin.color.ArgbColor
import io.legado.app.core.skin.color.ColorMix
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 色板派生层单测：槽位齐全、缺色回落、自检失败清单、明暗两套文字取向。
 * 纯 JVM，不依赖 Android / Compose 运行时。
 */
class SkinPaletteBuildTest {

    private val lightBase = PaletteBuild.SkinBase(
        base = 0xFFF6F1E6L,
        ink = 0xFF221D15L,
        accent = 0xFFA8823CL,
        warn = 0xFFB86432L,
        isDark = false,
    )

    private val darkBase = PaletteBuild.SkinBase(
        base = 0xFF2A2419L,
        ink = 0xFFF2E8D0L,
        accent = 0xFFD9B45CL,
        warn = 0xFFE08A4AL,
        isDark = true,
    )

    @Test
    fun `槽位枚举共七槽`() {
        assertEquals(7, PaletteSlot.ALL.size)
    }

    @Test
    fun `兜底七槽全不透明`() {
        PaletteSlot.ALL.forEach { slot ->
            assertFalse("${slot.label} 不应全透明", ArgbColor.of(PaletteFallback.color(slot)).isTransparent)
        }
    }

    @Test
    fun `亮套派生 主文取深色`() {
        val plate = PaletteBuild.build(lightBase)
        val primary = ArgbColor.of(plate.color(PaletteSlot.TEXT_PRIMARY))
        assertTrue(primary.red < 80)
    }

    @Test
    fun `暗套派生 主文取浅色`() {
        val plate = PaletteBuild.build(darkBase)
        val primary = ArgbColor.of(plate.color(PaletteSlot.TEXT_PRIMARY))
        assertTrue(primary.red > 180)
    }

    @Test
    fun `派生整板七槽齐全 无透明空槽`() {
        val plate = PaletteBuild.build(lightBase)
        assertEquals(7, plate.entries().size)
        plate.entries().forEach { (slot, argb) ->
            assertFalse("${slot.label} 不应全透明", ArgbColor.of(argb).isTransparent)
        }
    }

    @Test
    fun `兜底整板七槽可取`() {
        val plate = PaletteBuild.fallback()
        assertEquals(7, plate.entries().size)
        assertEquals(PaletteFallback.BACKGROUND, plate.color(PaletteSlot.BACKGROUND))
    }

    @Test
    fun `兜底板自检通过 失败清单为空`() {
        val result = PaletteCheck.check(PaletteBuild.fallback())
        assertTrue(result.pass)
        assertTrue(result.failures.isEmpty())
    }

    @Test
    fun `中灰板自检失败 清单含主文槽`() {
        val gray = PaletteBuild.SkinBase(
            base = 0xFF808080L,
            ink = 0xFF808080L,
            accent = 0xFF808080L,
            warn = 0xFF808080L,
            isDark = false,
        )
        val result = PaletteCheck.check(PaletteBuild.build(gray))
        assertFalse(result.pass)
        assertTrue(result.failures.contains(PaletteSlot.TEXT_PRIMARY))
    }

    @Test
    fun `底色种子透明 回落兜底底`() {
        val missing = lightBase.copy(base = 0x00000000L)
        val plate = PaletteBuild.build(missing)
        assertEquals(PaletteFallback.BACKGROUND, plate.color(PaletteSlot.BACKGROUND))
    }

    @Test
    fun `浮起面与底不同`() {
        val plate = PaletteBuild.build(lightBase)
        assertFalse(plate.color(PaletteSlot.SURFACE) == plate.color(PaletteSlot.BACKGROUND))
    }

    @Test
    fun `强调槽透传种子`() {
        val plate = PaletteBuild.build(lightBase)
        assertEquals(lightBase.accent, plate.color(PaletteSlot.ACCENT))
    }

    @Test
    fun `次文为主文与底按 0 点 45 混出`() {
        val plate = PaletteBuild.build(lightBase)
        val expected = ColorMix.mix(
            plate.color(PaletteSlot.TEXT_PRIMARY),
            plate.color(PaletteSlot.BACKGROUND),
            0.45,
        )
        assertEquals(expected, plate.color(PaletteSlot.TEXT_SECONDARY))
    }

    @Test
    fun `未知角色键反查为空`() {
        assertNull(PaletteSlot.byRoleKey("not-a-slot"))
    }
}
