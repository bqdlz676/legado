package io.legado.app.core.text.layout.warmap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sin

/**
 * 箭头两翼单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单⑤–⑦：两翼对称且法向正确；末段过短判 invalid 返空；
 * lengthPx ≤0 钳制标 clamped。
 */
class ArrowHeadTest {

    private fun horizontal(): List<WarPoint> =
        listOf(WarPoint(0.0, 0.0), WarPoint(10.0, 0.0))

    /** ⑤ 两翼关于前进方向镜像对称，法向偏移等长反向，翼长符合给定值。 */
    @Test
    fun `两翼对称且法向正确`() {
        val len = 12.0
        val spread = 30.0
        val result = ArrowHead.head(horizontal(), lengthPx = len, spreadDeg = spread)

        assertTrue(result.valid)
        assertFalse(result.invalid)
        assertEquals(2, result.wings.size)
        val left = result.wings[0]
        val right = result.wings[1]

        // 关于 x 轴（前进方向）镜像：y 反号、x 相等。
        assertEquals(left.x, right.x, 1e-9)
        assertEquals(left.y, -right.y, 1e-9)
        // 翼根在终点，两翼翼长相等。
        val root = WarPoint(10.0, 0.0)
        assertEquals(len, hypot(left.x - root.x, left.y - root.y), 1e-9)
        assertEquals(len, hypot(right.x - root.x, right.y - root.y), 1e-9)
        // 法向偏移 = 翼长 × sin(半张角)，两侧等大反向。
        val normalOffset = len * sin(spread * PI / 180.0)
        assertEquals(normalOffset, abs(left.y - root.y), 1e-9)
        assertEquals(normalOffset, abs(right.y - root.y), 1e-9)
    }

    /** ⑥ 末段过短（<1e-3）判 invalid，两翼返空；单点列同样 invalid。 */
    @Test
    fun `末段过短判 invalid 返空`() {
        val short = ArrowHead.head(
            listOf(WarPoint(0.0, 0.0), WarPoint(1e-7, 0.0)),
            lengthPx = 12.0,
        )
        assertTrue(short.invalid)
        assertFalse(short.valid)
        assertTrue(short.wings.isEmpty())

        val single = ArrowHead.head(listOf(WarPoint(0.0, 0.0)), lengthPx = 12.0)
        assertTrue(single.invalid)
        assertTrue(single.wings.isEmpty())
    }

    /** ⑦ lengthPx ≤0：钳到默认翼长 12 并标 clamped，两翼仍有效。 */
    @Test
    fun `翼长非正钳制标 clamped`() {
        val result = ArrowHead.head(horizontal(), lengthPx = 0.0)

        assertTrue(result.clamped)
        assertTrue(result.valid)
        val root = WarPoint(10.0, 0.0)
        result.wings.forEach {
            assertEquals(
                ArrowHead.DEFAULT_LENGTH_PX,
                hypot(it.x - root.x, it.y - root.y),
                1e-9,
            )
        }
    }
}
