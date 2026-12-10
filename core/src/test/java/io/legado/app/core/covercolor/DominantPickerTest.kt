package io.legado.app.core.covercolor

import io.legado.app.core.covercolor.pick.AccentPicker
import io.legado.app.core.covercolor.pick.ColorMood
import io.legado.app.core.covercolor.pick.ColorMoodResolver
import io.legado.app.core.covercolor.pick.ContrastPicker
import io.legado.app.core.covercolor.pick.DominantPicker
import io.legado.app.core.covercolor.sample.Histogram
import io.legado.app.core.covercolor.sample.HistogramBuilder
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 选色测试：覆盖空直方图默认灰、最高频展开不透明、黑白文字、情绪三档、点缀兜底。
 */
class DominantPickerTest {

    private fun sampleHistogram(): Histogram {
        val pixels = intArrayOf(
            0xFF223344.toInt(), 0xFF223344.toInt(), 0xFF223344.toInt(),
            0xFFAABBCC.toInt(), 0xFFAABBCC.toInt()
        )
        return HistogramBuilder.build(pixels, 1)
    }

    @Test
    fun `空直方图回默认中灰`() {
        val empty = Histogram(emptyMap())
        assertEquals(0xFF808080.toInt(), DominantPicker.dominant(empty))
    }

    @Test
    fun `最高频色展开为不透明 ARGB`() {
        val h = sampleHistogram()
        val d = DominantPicker.dominant(h)
        assertEquals(0xFF, (d ushr 24) and 0xFF)
        // 0x22 高 4 位为 2，还原仍为 0x22；0x33→0x33；0x44→0x44
        assertEquals(0x22, (d ushr 16) and 0xFF)
        assertEquals(0x33, (d ushr 8) and 0xFF)
        assertEquals(0x44, d and 0xFF)
    }

    @Test
    fun `文字色按亮度黑白二选一`() {
        assertEquals(0xFF000000.toInt(), ContrastPicker.textOn(0xFFFFFFFF.toInt()))
        assertEquals(0xFF000000.toInt(), ContrastPicker.textOn(0xFFFFE0B0.toInt()))
        assertEquals(0xFFFFFFFF.toInt(), ContrastPicker.textOn(0xFF000000.toInt()))
        assertEquals(0xFFFFFFFF.toInt(), ContrastPicker.textOn(0xFF102030.toInt()))
    }

    @Test
    fun `情绪三档判定`() {
        assertEquals(ColorMood.WARM, ColorMoodResolver.of(0xFFE03020.toInt()))
        assertEquals(ColorMood.WARM, ColorMoodResolver.of(0xFFF5A020.toInt()))
        assertEquals(ColorMood.COOL, ColorMoodResolver.of(0xFF2050D0.toInt()))
        assertEquals(ColorMood.COOL, ColorMoodResolver.of(0xFF20B0C0.toInt()))
        assertEquals(ColorMood.NEUTRAL, ColorMoodResolver.of(0xFF808080.toInt()))
        assertEquals(ColorMood.NEUTRAL, ColorMoodResolver.of(0xFF50A050.toInt()))
    }

    @Test
    fun `点缀色取第二高频，频次不足或唯一候选回退主色`() {
        val h = sampleHistogram()
        val accent = AccentPicker.accent(h, 2)
        assertEquals(0xFF, (accent ushr 24) and 0xFF)
        assertEquals(0xAA, (accent ushr 16) and 0xFF)

        val weak = intArrayOf(0xFF223344.toInt(), 0xFF223344.toInt(), 0xFF111111.toInt())
        val h2 = HistogramBuilder.build(weak, 1)
        assertEquals(DominantPicker.dominant(h2), AccentPicker.accent(h2, 2))

        val single = intArrayOf(0xFF223344.toInt())
        val h3 = HistogramBuilder.build(single, 1)
        assertEquals(DominantPicker.dominant(h3), AccentPicker.accent(h3, 2))
    }
}
