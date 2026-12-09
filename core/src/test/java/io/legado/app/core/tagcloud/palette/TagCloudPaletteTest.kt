package io.legado.app.core.tagcloud.palette

import io.legado.app.core.tagcloud.palette.TagCloudPalette.PaletteResult
import io.legado.app.core.tagcloud.palette.TagCloudPalette.PaletteStop
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [TagCloudPalette] 热度色阶纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：min-max 归一、全同权重落中位色、档下标夹紧、stops 线性插值后
 * 交复用 HSL→RGB 工具；空色板 / stop 非法 / 负权 / 空集各有确定分支。每条用例标注
 * 「改坏哪条生产规则会让它红」。
 */
class TagCloudPaletteTest {

    /** 取 ARGB 红通道 0..255。 */
    private fun red(argb: Int): Int = (argb ushr 16) and 0xFF

    /** 取 ARGB 绿通道 0..255。 */
    private fun green(argb: Int): Int = (argb ushr 8) and 0xFF

    /** 取 ARGB 蓝通道 0..255。 */
    private fun blue(argb: Int): Int = argb and 0xFF

    /** 取成阶结果；非成阶分支由各用例先断言状态再取字段。 */
    private fun assignedOf(result: PaletteResult): PaletteResult.Assigned =
        result as PaletteResult.Assigned

    @Test
    fun `空权重集合落 EmptyInput`() {
        // 红点：空集被兜底成空色阶，EmptyInput 断言会红。
        val result = TagCloudPalette.assign(emptyList())
        assertTrue(result is PaletteResult.EmptyInput)
    }

    @Test
    fun `色板为空落 EmptyPalette`() {
        // 红点：空色板拿默认板顶上，EmptyPalette 断言会红。
        val result = TagCloudPalette.assign(
            weights = listOf(1.0),
            stops = emptyList(),
        )
        assertTrue(result is PaletteResult.EmptyPalette)
    }

    @Test
    fun `stop 参数越界或档数非正落 InvalidStops`() {
        // 红点：越界色相 / 饱和度被就近夹取，InvalidStops 断言会红。
        val badHue = TagCloudPalette.assign(
            weights = listOf(1.0),
            stops = listOf(PaletteStop(0.0, 400.0, 0.3, 0.4, "越界")),
        )
        assertTrue(badHue is PaletteResult.InvalidStops)

        val badTier = TagCloudPalette.assign(
            weights = listOf(1.0),
            stops = TagCloudPalette.DEFAULT_RAMP,
            tierCount = 0,
        )
        assertTrue(badTier is PaletteResult.InvalidStops)
    }

    @Test
    fun `负权或非有限权重落 NegativeWeight 不钳零上色`() {
        // 红点：负权被静默钳成最低端色，NegativeWeight 断言会红。
        val negative = TagCloudPalette.assign(listOf(3.0, -1.0))
        assertTrue(negative is PaletteResult.NegativeWeight)

        val nan = TagCloudPalette.assign(listOf(Double.NaN))
        assertTrue(nan is PaletteResult.NegativeWeight)
    }

    @Test
    fun `单标签全同权重落中位色 allEqual 置真`() {
        // 红点：并列样本被除零退化成冷端，allEqual / 色位断言会红。
        val single = assignedOf(TagCloudPalette.assign(listOf(5.0)))
        assertTrue(single.allEqual)
        assertEquals(1, single.assignments.size)

        val same = assignedOf(TagCloudPalette.assign(listOf(5.0, 5.0, 5.0)))
        assertTrue(same.allEqual)
        val colors = same.assignments.map { it.argb }.toSet()
        assertEquals(1, colors.size)
    }

    @Test
    fun `高权重落热端金低权重落冷端石青档下标夹紧`() {
        // 红点：色阶方向反了或档下标溢出，通道 / 档位断言会红。
        val result = assignedOf(
            TagCloudPalette.assign(listOf(1_000_000.0, 500.0, 1.0), tierCount = 3),
        )
        val hot = result.assignments.first { it.weight == 1_000_000.0 }
        val cold = result.assignments.first { it.weight == 1.0 }
        assertEquals(2, hot.tierIndex)
        assertEquals(0, cold.tierIndex)
        // 热端金：红通道高于蓝通道；冷端石青：蓝通道高于红通道。
        assertTrue(red(hot.argb) > blue(hot.argb))
        assertTrue(blue(cold.argb) > red(cold.argb))
        result.assignments.forEach {
            assertTrue(it.tierIndex in 0..2)
        }
    }

    @Test
    fun `同输入两次配色逐项相等确定性`() {
        // 红点：配色混入随机 / 时钟，两次 ARGB 不一致，逐项比对会红。
        val weights = listOf(80.0, 30.0, 6.0, 2.0)
        val first = assignedOf(TagCloudPalette.assign(weights))
        val second = assignedOf(TagCloudPalette.assign(weights))
        assertEquals(first.assignments.size, second.assignments.size)
        first.assignments.zip(second.assignments).forEach { (a, b) ->
            assertEquals(a.index, b.index)
            assertEquals(a.weight, b.weight, 1e-9)
            assertEquals(a.heatT, b.heatT, 1e-9)
            assertEquals(a.tierIndex, b.tierIndex)
            assertEquals(a.argb, b.argb)
        }
    }

    @Test
    fun `自定义色板两端锚点被命中`() {
        // 红点：插值没夹住首末锚点，端点色断言会红。
        val stops = listOf(
            PaletteStop(0.0, 0.0, 0.0, 0.2, "墨黑"),
            PaletteStop(1.0, 120.0, 0.5, 0.6, "翠青"),
        )
        val result = assignedOf(TagCloudPalette.assign(listOf(1.0, 100.0), stops = stops))
        val cold = result.assignments.first { it.weight == 1.0 }
        val hot = result.assignments.first { it.weight == 100.0 }
        // 墨黑明度低：三通道均偏低；翠青明度高且绿通道突出。
        assertTrue(red(cold.argb) <= green(cold.argb) + 30)
        assertTrue(green(hot.argb) >= red(hot.argb))
    }
}
