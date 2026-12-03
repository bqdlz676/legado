package io.legado.app.core.text.layout.ribbon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 绶带规格单测：带高 / 切角 / 燕尾越界钳制与留痕。纯 JVM 夹具，不读资产、不联网。
 */
class RibbonSpecTest {

    // ① heightPx ≤0：钳到缺省 28 并标 clamped。
    @Test
    fun `nonpositive height clamps to default and flagged`() {
        val spec = RibbonSpec.of(0f, 4f, 2f, 200f)
        assertTrue(spec.clamped)
        assertEquals(RibbonSpec.DEFAULT_HEIGHT, spec.heightPx, 1e-6f)

        val negative = RibbonSpec.of(-12f, 4f, 2f, 200f)
        assertTrue(negative.clamped)
        assertEquals(RibbonSpec.DEFAULT_HEIGHT, negative.heightPx, 1e-6f)
    }

    // ② cutPx 越界：负值钳 0、超带高钳到带高，均标 clamped。
    @Test
    fun `out of range cut clamps into bounds and flagged`() {
        val negative = RibbonSpec.of(28f, -3f, 2f, 200f)
        assertTrue(negative.clamped)
        assertEquals(0f, negative.cutPx, 1e-6f)

        val tooTall = RibbonSpec.of(28f, 40f, 2f, 200f)
        assertTrue(tooTall.clamped)
        assertEquals(28f, tooTall.cutPx, 1e-6f)
    }

    // ③ tailPx 负值：钳 0 并标 clamped。
    @Test
    fun `negative tail clamps to zero and flagged`() {
        val spec = RibbonSpec.of(28f, 4f, -5f, 200f)
        assertTrue(spec.clamped)
        assertEquals(0f, spec.tailPx, 1e-6f)
    }

    // 合法非负规格原样生效，不标 clamped。
    @Test
    fun `valid spec passes through`() {
        val spec = RibbonSpec.of(28f, 6f, 4f, 200f)
        assertFalse(spec.clamped)
        assertEquals(28f, spec.heightPx, 1e-6f)
        assertEquals(6f, spec.cutPx, 1e-6f)
        assertEquals(4f, spec.tailPx, 1e-6f)
        assertEquals(200f, spec.maxWidthPx, 1e-6f)
    }
}
