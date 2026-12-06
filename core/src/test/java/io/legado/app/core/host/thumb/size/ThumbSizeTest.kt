package io.legado.app.core.host.thumb.size

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/**
 * 尺寸策略单测：适配三档、取整对齐、超限二次压缩逐条对照派单判据，断言均为具体值。
 */
class ThumbSizeTest {

    private fun spec(w: Int = 200, h: Int = 200) = ThumbSpec(w, h, ThumbQuality.MEDIUM)

    @Test
    fun `spec rejects non-positive width`() {
        assertThrows(IllegalArgumentException::class.java) { ThumbSpec(0, 100, ThumbQuality.LOW) }
    }

    @Test
    fun `spec rejects non-positive height`() {
        assertThrows(IllegalArgumentException::class.java) { ThumbSpec(100, -1, ThumbQuality.LOW) }
    }

    @Test
    fun `spec reports max min edge and aspect`() {
        val s = ThumbSpec(160, 90, ThumbQuality.HIGH)
        assertEquals(160, s.maxEdge)
        assertEquals(90, s.minEdge)
        assertEquals(160.0 / 90.0, s.aspect, 1e-9)
    }

    @Test
    fun `contain fits landscape into square box`() {
        val (w, h) = ThumbFit.CONTAIN.compute(400, 200, 200, 200)
        assertEquals(200, w)
        assertEquals(100, h)
    }

    @Test
    fun `contain fits portrait into square box`() {
        val (w, h) = ThumbFit.CONTAIN.compute(200, 400, 200, 200)
        assertEquals(100, w)
        assertEquals(200, h)
    }

    @Test
    fun `cover fills landscape into square box`() {
        val (w, h) = ThumbFit.COVER.compute(400, 200, 200, 200)
        assertEquals(400, w)
        assertEquals(200, h)
    }

    @Test
    fun `cover fills portrait into square box`() {
        val (w, h) = ThumbFit.COVER.compute(200, 400, 200, 200)
        assertEquals(200, w)
        assertEquals(400, h)
    }

    @Test
    fun `fill stretches to exact target`() {
        val (w, h) = ThumbFit.FILL.compute(400, 200, 200, 200)
        assertEquals(200, w)
        assertEquals(200, h)
    }

    @Test
    fun `rounding strategies land on expected integers`() {
        assertEquals(2, ThumbRound.FLOOR.apply(2.7))
        assertEquals(3, ThumbRound.CEIL.apply(2.2))
        assertEquals(3, ThumbRound.NEAREST.apply(2.5))
        assertEquals(2, ThumbRound.NEAREST.apply(2.4))
    }

    @Test
    fun `align horizontal offsets left center right`() {
        assertEquals(0, ThumbAlign.TOP_LEFT.offsetX(100, 60))
        assertEquals(20, ThumbAlign.TOP_CENTER.offsetX(100, 60))
        assertEquals(40, ThumbAlign.TOP_RIGHT.offsetX(100, 60))
    }

    @Test
    fun `align vertical offsets and short source clamps to zero`() {
        assertEquals(0, ThumbAlign.TOP_LEFT.offsetY(100, 60))
        assertEquals(20, ThumbAlign.MIDDLE_CENTER.offsetY(100, 60))
        assertEquals(40, ThumbAlign.BOTTOM_RIGHT.offsetY(100, 60))
        assertEquals(0, ThumbAlign.MIDDLE_CENTER.offsetY(40, 60))
    }

    @Test
    fun `limit leaves small image untouched`() {
        val (w, h) = ThumbLimit.apply(800, 400, ThumbLimit.DEFAULT_MAX_EDGE)
        assertEquals(800, w)
        assertEquals(400, h)
    }

    @Test
    fun `limit compresses oversized image proportionally`() {
        val (w, h) = ThumbLimit.apply(2000, 1000, 1024)
        assertEquals(1024, w)
        assertEquals(512, h)
    }

    @Test
    fun `fit rejects non-positive source`() {
        assertThrows(IllegalArgumentException::class.java) { ThumbFit.CONTAIN.compute(0, 200, 200, 200) }
    }

    @Test
    fun `fit from name falls back to contain on unknown`() {
        assertEquals(ThumbFit.CONTAIN, ThumbFit.fromName("nope"))
        assertEquals(ThumbFit.COVER, ThumbFit.fromName("cover"))
    }

    @Test
    fun `align from name falls back to center on unknown`() {
        assertEquals(ThumbAlign.MIDDLE_CENTER, ThumbAlign.fromName(null))
        assertEquals(ThumbAlign.TOP_RIGHT, ThumbAlign.fromName("top_right"))
    }
}
