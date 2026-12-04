package io.legado.app.core.text.layout.tatter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 孔位场单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单③同种子孔位逐字段相等；④孔位全落在页内；⑤页尺寸 ≤0 判 invalid。
 * 夹具页 300×480，规格孔数 6、半径 10。
 */
class HoleFieldTest {

    private fun spec(holeCount: Int = 6, holeRadiusPx: Double = 10.0) =
        WearSpec.of(holeCount, holeRadiusPx, tearDepthPx = 0.0, cornerCutPx = 0.0, 300.0, 480.0)

    // ③ 同 seed 两次调用逐字段相等：圆心、半径、次序全部一致。
    @Test
    fun `same seed yields identical holes`() {
        val first = HoleField.holes(spec(), 300.0, 480.0, seed = 42L)
        val second = HoleField.holes(spec(), 300.0, 480.0, seed = 42L)

        assertFalse(first.invalid)
        assertEquals(first.seed, second.seed)
        assertEquals(first.holes, second.holes)
    }

    // ④ 每孔整圆落在页内：圆心 ∈ [r, W−r] × [r, H−r]。
    @Test
    fun `all holes stay inside page`() {
        val field = HoleField.holes(spec(), 300.0, 480.0, seed = 7L)
        for (hole in field.holes) {
            assertTrue(hole.cx >= hole.radiusPx)
            assertTrue(hole.cx <= 300.0 - hole.radiusPx)
            assertTrue(hole.cy >= hole.radiusPx)
            assertTrue(hole.cy <= 480.0 - hole.radiusPx)
        }
    }

    // ⑤ 页宽 / 页高 ≤0 或非有限判 invalid，返空列表不抛。
    @Test
    fun `non positive page judged invalid`() {
        val zeroW = HoleField.holes(spec(), 0.0, 480.0, seed = 1L)
        assertTrue(zeroW.invalid)
        assertTrue(zeroW.holes.isEmpty())

        val negativeH = HoleField.holes(spec(), 300.0, -12.0, seed = 1L)
        assertTrue(negativeH.invalid)
        assertTrue(negativeH.holes.isEmpty())

        val nanPage = HoleField.holes(spec(), Double.NaN, 480.0, seed = 1L)
        assertTrue(nanPage.invalid)
    }
}
