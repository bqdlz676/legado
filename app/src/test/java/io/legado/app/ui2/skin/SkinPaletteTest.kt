package io.legado.app.ui2.skin

import io.legado.app.ui2.skin.model.SkinPalette
import io.legado.app.ui2.skin.spec.BuiltinSkins
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min

class SkinPaletteTest {

    private val builtins = listOf(
        BuiltinSkins.silkInkGold,
        BuiltinSkins.celadonNightRain,
        BuiltinSkins.ricePaperPure,
    )

    @Test
    fun `slot names cover all declared palette fields`() {
        assertEquals(26, SkinPalette.SLOT_NAMES.size)
    }

    @Test
    fun `silk builtin has no missing slots`() {
        assertTrue(BuiltinSkins.silkInkGold.palette.missingSlots().isEmpty())
    }

    @Test
    fun `celadon builtin has no missing slots`() {
        assertTrue(BuiltinSkins.celadonNightRain.palette.missingSlots().isEmpty())
    }

    @Test
    fun `rice paper builtin has no missing slots`() {
        assertTrue(BuiltinSkins.ricePaperPure.palette.missingSlots().isEmpty())
    }

    @Test
    fun `missing slots reports a zero-alpha slot by name`() {
        val broken = BuiltinSkins.silkInkGold.palette.copy(ink1 = 0x00000000L)
        assertEquals(listOf("ink1"), broken.missingSlots())
    }

    @Test
    fun `missing slots excludes filled slots`() {
        assertFalse(BuiltinSkins.silkInkGold.palette.missingSlots().contains("textPrimary"))
    }

    @Test
    fun `every builtin slot alpha is non zero`() {
        builtins.forEach { spec ->
            SkinPalette.SLOT_NAMES.forEach { name ->
                val argb = slotValue(spec.palette, name)
                assertTrue("${spec.name}.$name alpha 为 0", (argb ushr 24) and 0xFFL != 0L)
            }
        }
    }

    @Test
    fun `silk primary text on paper base passes readable contrast`() {
        val p = BuiltinSkins.silkInkGold.palette
        assertTrue(contrast(p.textPrimary, p.paperBase) >= 4.5)
    }

    @Test
    fun `rice paper primary text on paper base passes readable contrast`() {
        val p = BuiltinSkins.ricePaperPure.palette
        assertTrue(contrast(p.textPrimary, p.paperBase) >= 4.5)
    }

    @Test
    fun `celadon contrast ratio is computable and above one`() {
        val p = BuiltinSkins.celadonNightRain.palette
        assertTrue(contrast(p.textPrimary, p.paperBase) > 1.0)
    }

    @Test
    fun `palette copy keeps equality`() {
        val original = BuiltinSkins.silkInkGold.palette
        assertEquals(original, original.copy())
    }

    @Test
    fun `gold slots are distinct from ink slots`() {
        val p = BuiltinSkins.silkInkGold.palette
        assertTrue(p.gold1 != p.ink1 && p.gold2 != p.ink2 && p.gold3 != p.ink3)
    }

    @Test
    fun `reported missing names are declared slot names`() {
        val broken = BuiltinSkins.celadonNightRain.palette.copy(scrim = 0L, accent = 0L)
        assertTrue(broken.missingSlots().all { it in SkinPalette.SLOT_NAMES })
        assertEquals(setOf("scrim", "accent"), broken.missingSlots().toSet())
    }

    @Test
    fun `scrim alpha is present in every builtin`() {
        builtins.forEach { spec ->
            assertTrue((spec.palette.scrim ushr 24) and 0xFFL != 0L)
        }
    }

    private fun slotValue(palette: SkinPalette, name: String): Long = when (name) {
        "ink1" -> palette.ink1
        "ink2" -> palette.ink2
        "ink3" -> palette.ink3
        "ink4" -> palette.ink4
        "ink5" -> palette.ink5
        "gold1" -> palette.gold1
        "gold2" -> palette.gold2
        "gold3" -> palette.gold3
        "paperBase" -> palette.paperBase
        "paperRaised" -> palette.paperRaised
        "paperSunken" -> palette.paperSunken
        "surfaceOverlay" -> palette.surfaceOverlay
        "strokeHairline" -> palette.strokeHairline
        "strokeStrong" -> palette.strokeStrong
        "textPrimary" -> palette.textPrimary
        "textSecondary" -> palette.textSecondary
        "textTertiary" -> palette.textTertiary
        "accent" -> palette.accent
        "warn" -> palette.warn
        "success" -> palette.success
        "info" -> palette.info
        "scrim" -> palette.scrim
        "glowWarm" -> palette.glowWarm
        "glowCool" -> palette.glowCool
        "particleInk" -> palette.particleInk
        "particleGold" -> palette.particleGold
        else -> throw IllegalArgumentException(name)
    }

    private fun luminance(color: Long): Double {
        fun channel(v: Double): Double =
            if (v <= 0.03928) v / 12.92 else Math.pow((v + 0.055) / 1.055, 4.0)
        val r = channel(((color ushr 16) and 0xFF) / 255.0)
        val g = channel(((color ushr 8) and 0xFF) / 255.0)
        val b = channel((color and 0xFF) / 255.0)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    private fun contrast(a: Long, b: Long): Double {
        val l1 = luminance(a)
        val l2 = luminance(b)
        val hi = max(l1, l2)
        val lo = min(l1, l2)
        return (hi + 0.05) / (lo + 0.05)
    }
}
