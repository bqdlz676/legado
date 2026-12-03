package io.legado.app.core.text.layout.axle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 卷轴轴头规格单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单①尺寸负值钳 0 标 invalid；②两轴之和超页高一半判 tooTall，各压到页高四分之一。
 */
class AxleSpecTest {

    // ① 轴头 / 卷边尺寸 <0 或非有限判 invalid 并钳 0；留白负值单独钳 0 标 clamped。
    @Test
    fun `negative axle sizes clamp to zero and mark invalid`() {
        val negativeHead = AxleSpec.of(
            headPx = -3f, tailPx = 10f, rollPx = 20f,
            headGapPx = 10f, rollGapPx = 8f, side = AxleSide.RIGHT, pageHeightPx = 300f,
        )
        assertTrue(negativeHead.invalid)
        assertFalse(negativeHead.clamped)
        assertEquals(0f, negativeHead.headPx, 1e-6f)
        assertEquals(10f, negativeHead.tailPx, 1e-6f)

        val negativeRoll = AxleSpec.of(
            headPx = 40f, tailPx = 30f, rollPx = -5f,
            headGapPx = 10f, rollGapPx = 8f, side = AxleSide.LEFT, pageHeightPx = 300f,
        )
        assertTrue(negativeRoll.invalid)
        assertEquals(0f, negativeRoll.rollPx, 1e-6f)

        val nanHead = AxleSpec.of(
            headPx = Float.NaN, tailPx = 30f, rollPx = 20f,
            headGapPx = 10f, rollGapPx = 8f, side = AxleSide.NONE, pageHeightPx = 300f,
        )
        assertTrue(nanHead.invalid)

        // 留白为负：不进 invalid，钳 0 标 clamped。
        val negativeGap = AxleSpec.of(
            headPx = 40f, tailPx = 30f, rollPx = 20f,
            headGapPx = -5f, rollGapPx = -2f, side = AxleSide.NONE, pageHeightPx = 300f,
        )
        assertFalse(negativeGap.invalid)
        assertTrue(negativeGap.clamped)
        assertEquals(0f, negativeGap.headGapPx, 1e-6f)
        assertEquals(0f, negativeGap.rollGapPx, 1e-6f)

        val valid = AxleSpec.of(
            headPx = 40f, tailPx = 30f, rollPx = 20f,
            headGapPx = 10f, rollGapPx = 8f, side = AxleSide.RIGHT, pageHeightPx = 300f,
        )
        assertFalse(valid.invalid)
        assertFalse(valid.clamped)
    }

    // ② 两轴之和超页高一半判 tooTall；上下各压到页高四分之一，合占半页。
    @Test
    fun `tall axles are each pressed to a quarter of page height`() {
        val tall = AxleSpec.of(
            headPx = 100f, tailPx = 100f, rollPx = 0f,
            headGapPx = 0f, rollGapPx = 0f, side = AxleSide.NONE, pageHeightPx = 300f,
        )
        // 100 + 100 = 200 > 300/2 = 150；各压到 75（300/4）。
        assertTrue(tall.tooTall)
        assertEquals(75f, tall.headPx, 1e-6f)
        assertEquals(75f, tall.tailPx, 1e-6f)

        val slim = AxleSpec.of(
            headPx = 40f, tailPx = 40f, rollPx = 0f,
            headGapPx = 0f, rollGapPx = 0f, side = AxleSide.NONE, pageHeightPx = 300f,
        )
        assertFalse(slim.tooTall)
        assertEquals(40f, slim.headPx, 1e-6f)
        assertEquals(40f, slim.tailPx, 1e-6f)
    }
}
