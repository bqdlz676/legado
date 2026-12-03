package io.legado.app.core.text.layout.blend

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BlendMode] 解码回落与五条通道公式端点单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：未知名回落 NORMAL 标 invalid；multiply 白底色透上层、黑底色压黑；
 * screen 黑底色透底层；overlay 暗底走叠底、亮底走滤色。每条用例标注改坏哪条规则会让它红。
 */
class BlendModeTest {

    /** ①decode 未知回落 NORMAL 标 invalid：null / 空串 / 未知名全部回落，命中名不标 invalid。 */
    @Test
    fun `未知模式名回落 NORMAL 并标 invalid`() {
        val unknown = BlendMode.decode("BILINEAR")
        assertEquals(BlendMode.NORMAL, unknown.mode)
        assertTrue(unknown.invalid)

        val nullName = BlendMode.decode(null)
        assertEquals(BlendMode.NORMAL, nullName.mode)
        assertTrue(nullName.invalid)

        val blank = BlendMode.decode("   ")
        assertEquals(BlendMode.NORMAL, blank.mode)
        assertTrue(blank.invalid)

        val hit = BlendMode.decode(" Overlay ")
        assertEquals(BlendMode.OVERLAY, hit.mode)
        assertFalse(hit.invalid)
    }

    /** ②multiply 底色 255 逐位等于上层：整数乘除不做浮点近似，纯白底不漂出色差。 */
    @Test
    fun `multiply 白底通道等于上层`() {
        assertEquals(130, BlendMode.MULTIPLY.blend(255, 130))
        assertEquals(90, BlendMode.MULTIPLY.blend(255, 90))
        assertEquals(200, BlendMode.MULTIPLY.blend(255, 200))
    }

    /** ③multiply 底色 0 结果为 0 且不除零：黑底压黑，任意上层通道都得 0。 */
    @Test
    fun `multiply 黑底通道为零且不除零`() {
        assertEquals(0, BlendMode.MULTIPLY.blend(0, 180))
        assertEquals(0, BlendMode.MULTIPLY.blend(0, 255))
        assertEquals(0, BlendMode.MULTIPLY.blend(0, 0))
    }

    /** ④screen 上层 0 结果等于底层：滤色黑上层不改变底色。 */
    @Test
    fun `screen 黑上层通道等于底层`() {
        assertEquals(120, BlendMode.SCREEN.blend(120, 0))
        assertEquals(37, BlendMode.SCREEN.blend(37, 0))
        assertEquals(0, BlendMode.SCREEN.blend(0, 0))
    }

    /** ⑤overlay 暗底走 multiply 项、亮底走 screen 项：分流分支与参考公式逐位相等。 */
    @Test
    fun `overlay 暗底叠底亮底滤色`() {
        val darkBase = 30
        val top = 120
        val darkExpected = 2 * darkBase * top / 255
        assertEquals(darkExpected, BlendMode.OVERLAY.blend(darkBase, top))

        val brightBase = 225
        val brightExpected = 255 - 2 * (255 - brightBase) * (255 - top) / 255
        assertEquals(brightExpected, BlendMode.OVERLAY.blend(brightBase, top))
    }

    /** 端点兜底：base=0 与 base=255 在 overlay / soft_light 上不抛异常、不越界。 */
    @Test
    fun `overlay 与 soft_light 端点不除零不越界`() {
        for (mode in listOf(BlendMode.OVERLAY, BlendMode.SOFT_LIGHT)) {
            for (base in listOf(0, 255)) {
                for (top in listOf(0, 127, 255)) {
                    val out = mode.blend(base, top)
                    assertTrue(out in 0..255)
                }
            }
        }
    }
}
