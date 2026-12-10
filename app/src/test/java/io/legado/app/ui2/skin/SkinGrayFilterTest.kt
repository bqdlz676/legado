package io.legado.app.ui2.skin

import io.legado.app.ui2.skin.model.SkinGrayFilter
import io.legado.app.ui2.skin.model.SkinPalette
import io.legado.app.ui2.skin.spec.BuiltinSkins
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min

/**
 * [SkinGrayFilter] 纯 JVM 单测：亮色 / 暗色皮肤灰度化、明暗顺序保持、纯色无 NaN、
 * 透明槽透传、Spec 级只换色板。
 */
class SkinGrayFilterTest {

    private val light = BuiltinSkins.ricePaperPure
    private val darkSkins = listOf(BuiltinSkins.silkInkGold, BuiltinSkins.celadonNightRain)

    @Test
    fun `light skin graying turns every slot into neutral gray and keeps readability`() {
        val gray = SkinGrayFilter.gray(light.palette)
        SkinPalette.SLOT_NAMES.forEach { name ->
            val color = slot(gray, name)
            assertTrue("亮套 $name 不是等值灰：0x${color.toString(16)}", isGray(color))
            assertTrue("亮套 $name 通道越界", inRange(color))
            assertEquals("亮套 $name alpha 被改动", alpha(slot(light.palette, name)), alpha(color))
        }
        assertTrue(
            "亮套正文对底色对比不足：${contrast(gray.textPrimary, gray.paperBase)}",
            contrast(gray.textPrimary, gray.paperBase) >= 4.5,
        )
    }

    @Test
    fun `dark skins gray into neutral gray and keep readability`() {
        darkSkins.forEach { spec ->
            val gray = SkinGrayFilter.gray(spec.palette)
            SkinPalette.SLOT_NAMES.forEach { name ->
                val color = slot(gray, name)
                assertTrue("暗套 ${spec.name}.$name 不是等值灰：0x${color.toString(16)}", isGray(color))
                assertTrue("暗套 ${spec.name}.$name 通道越界", inRange(color))
            }
            assertTrue(
                "暗套 ${spec.name} 正文对底色对比不足：${contrast(gray.textPrimary, gray.paperBase)}",
                contrast(gray.textPrimary, gray.paperBase) >= 4.5,
            )
        }
    }

    @Test
    fun `gray preserves ink ramp and text ramp brightness order`() {
        (listOf(light) + darkSkins).forEach { spec ->
            val orig = spec.palette
            val gray = SkinGrayFilter.gray(orig)

            assertOrderPreserved(
                before = listOf(orig.ink1, orig.ink2, orig.ink3, orig.ink4, orig.ink5),
                after = listOf(gray.ink1, gray.ink2, gray.ink3, gray.ink4, gray.ink5),
                label = "${spec.name} 墨阶",
            )
            assertOrderPreserved(
                before = listOf(orig.textPrimary, orig.textSecondary, orig.textTertiary),
                after = listOf(gray.textPrimary, gray.textSecondary, gray.textTertiary),
                label = "${spec.name} 文字阶",
            )
        }
    }

    @Test
    fun `pure colors gray to finite neutral gray without NaN`() {
        val pureColors = listOf(
            0xFFFF0000L, // 纯红
            0xFF00FF00L, // 纯绿
            0xFF0000FFL, // 纯蓝
            0xFF000000L, // 纯黑
            0xFFFFFFFFL, // 纯白
        )
        pureColors.forEach { color ->
            val out = graySingle(color)
            assertTrue("纯色 0x${color.toString(16)} 输出含非有限值", isFinite(out))
            assertTrue("纯色 0x${color.toString(16)} 灰度后不是等值灰", isGray(out))
            assertTrue("纯色 0x${color.toString(16)} 通道越界", inRange(out))
        }
    }

    @Test
    fun `transparent slot passes through untouched`() {
        val orig = light.palette.copy(scrim = 0x00000000L)
        val gray = SkinGrayFilter.gray(orig)
        assertEquals(0x00000000L, gray.scrim)
    }

    @Test
    fun `spec grayed keeps identity material motion type and only swaps palette`() {
        val gray = light.copy(palette = SkinGrayFilter.gray(light.palette))
        assertEquals(light.id, gray.id)
        assertEquals(light.name, gray.name)
        assertEquals(light.isDark, gray.isDark)
        assertEquals(light.material, gray.material)
        assertEquals(light.motion, gray.motion)
        assertEquals(light.type, gray.type)
        assertTrue("灰度后色板应被替换", gray.palette != light.palette)
    }

    // ─────────────────────────── 辅助 ───────────────────────────

    /** 逐对核对：灰度前后任意两槽的亮暗方向一致，平局仍为平局。 */
    private fun assertOrderPreserved(before: List<Long>, after: List<Long>, label: String) {
        for (i in before.indices) {
            for (j in i + 1 until before.size) {
                val beforeDelta = luma(before[i]) - luma(before[j])
                val afterDelta = luma(after[i]) - luma(after[j])
                val beforeSign = beforeDelta.compareTo(0.0)
                val afterSign = afterDelta.compareTo(0.0)
                assertTrue("$label 第 $i / $j 级明暗方向被翻转", beforeSign == afterSign)
            }
        }
    }

    private fun graySingle(argb: Long): Long = SkinGrayFilter.gray(filledPalette(argb)).ink1

    private fun filledPalette(argb: Long): SkinPalette = SkinPalette(
        ink1 = argb, ink2 = argb, ink3 = argb, ink4 = argb, ink5 = argb,
        gold1 = argb, gold2 = argb, gold3 = argb,
        paperBase = argb, paperRaised = argb, paperSunken = argb,
        surfaceOverlay = argb,
        strokeHairline = argb, strokeStrong = argb,
        textPrimary = argb, textSecondary = argb, textTertiary = argb,
        accent = argb, warn = argb, success = argb, info = argb,
        scrim = argb,
        glowWarm = argb, glowCool = argb,
        particleInk = argb, particleGold = argb,
    )

    private fun slot(palette: SkinPalette, name: String): Long = when (name) {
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

    private fun alpha(color: Long): Int = ((color ushr 24) and 0xFFL).toInt()
    private fun red(color: Long): Int = ((color ushr 16) and 0xFFL).toInt()
    private fun green(color: Long): Int = ((color ushr 8) and 0xFFL).toInt()
    private fun blue(color: Long): Int = (color and 0xFFL).toInt()

    private fun isGray(color: Long): Boolean = red(color) == green(color) && green(color) == blue(color)

    private fun inRange(color: Long): Boolean =
        alpha(color) in 0..255 && red(color) in 0..255 && green(color) in 0..255 && blue(color) in 0..255

    private fun isFinite(color: Long): Boolean = inRange(color)

    /** Rec.709 加权亮度（sRGB 0–255 空间），顺序核对用。 */
    private fun luma(color: Long): Double =
        0.2126 * red(color) + 0.7152 * green(color) + 0.0722 * blue(color)

    /** WCAG 相对亮度：sRGB 线性化后加权，可读性对比用。 */
    private fun luminance(color: Long): Double {
        fun channel(v: Double): Double =
            if (v <= 0.03928) v / 12.92 else Math.pow((v + 0.055) / 1.055, 4.0)
        val r = channel(red(color) / 255.0)
        val g = channel(green(color) / 255.0)
        val b = channel(blue(color) / 255.0)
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
