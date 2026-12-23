package io.legado.app.core.heatcal

import io.legado.app.core.heatcal.level.HeatLevel
import io.legado.app.core.heatcal.level.LevelClassifier
import io.legado.app.core.heatcal.level.LevelPalette
import io.legado.app.core.heatcal.level.LevelThreshold
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 分级器与配色验收：五档门槛、负计数归零、乱序兜底、五档配色不透明且由浅入深。
 */
class LevelClassifierTest {

    // 常规升序门槛：low=3, mid=8, high=15, max=25。
    private val t = LevelThreshold(low = 3, mid = 8, high = 15, max = 25)

    @Test
    fun `classify five bands by threshold`() {
        assertEquals(HeatLevel.NONE, LevelClassifier.of(0, t))
        assertEquals(HeatLevel.NONE, LevelClassifier.of(2, t))
        assertEquals(HeatLevel.LOW, LevelClassifier.of(3, t))
        assertEquals(HeatLevel.MID, LevelClassifier.of(8, t))
        assertEquals(HeatLevel.HIGH, LevelClassifier.of(15, t))
        assertEquals(HeatLevel.MAX, LevelClassifier.of(25, t))
    }

    @Test
    fun `negative count treated as zero`() {
        assertEquals(HeatLevel.NONE, LevelClassifier.of(-1, t))
        assertEquals(HeatLevel.NONE, LevelClassifier.of(-100, t))
    }

    @Test
    fun `out-of-order thresholds fall back to previous`() {
        // high=4 低于 mid=9，兜底取 mid=9；其余门槛保持升序。
        val bad = LevelThreshold(low = 5, mid = 9, high = 4, max = 20)
        assertEquals(HeatLevel.NONE, LevelClassifier.of(4, bad))
        assertEquals(HeatLevel.LOW, LevelClassifier.of(5, bad))
        assertEquals(HeatLevel.HIGH, LevelClassifier.of(9, bad))
        assertEquals(HeatLevel.MAX, LevelClassifier.of(20, bad))
    }

    @Test
    fun `palette five levels opaque and ordered darkening`() {
        val none = LevelPalette.colorOf(HeatLevel.NONE)
        val low = LevelPalette.colorOf(HeatLevel.LOW)
        val mid = LevelPalette.colorOf(HeatLevel.MID)
        val high = LevelPalette.colorOf(HeatLevel.HIGH)
        val max = LevelPalette.colorOf(HeatLevel.MAX)

        // alpha 全为 0xFF，五档均不透明。
        assertTrue(none and 0xFF000000.toInt() == 0xFF000000.toInt())
        assertTrue(low and 0xFF000000.toInt() == 0xFF000000.toInt())
        assertTrue(mid and 0xFF000000.toInt() == 0xFF000000.toInt())
        assertTrue(high and 0xFF000000.toInt() == 0xFF000000.toInt())
        assertTrue(max and 0xFF000000.toInt() == 0xFF000000.toInt())

        // 亮度随档位递减：NONE 最浅，MAX 最深。
        assertTrue(luminance(none) > luminance(low))
        assertTrue(luminance(low) > luminance(mid))
        assertTrue(luminance(mid) > luminance(high))
        assertTrue(luminance(high) > luminance(max))
    }

    // 用 RGB 之和近似亮度，只用于比较同色系深浅，不依赖图形库。
    private fun luminance(color: Int): Int {
        val r = (color ushr 16) and 0xFF
        val g = (color ushr 8) and 0xFF
        val b = color and 0xFF
        return r + g + b
    }
}
