package io.legado.app.core.text.layout.titleblock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 题后留白单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单⑨留白取整到整行高标 snapped；⑩正文剩余不足压留白到 1 行标 squeezed、
 * 仍不足标 starved 并给降字号建议。
 */
class SpaceTest {

    private fun spec(lineH: Float = 30f) =
        TitleSpec.of(charSizePx = 18f, charGapPx = 2f, maxWidthPx = 200f,
            lineHeightPx = lineH, indentPx = 0f)

    @Test
    fun `留白吸附到整行高标 snapped`() {
        // 期望 1.5×30=45px，向上取整到 2 行 = 60px；剩余 240px 够两行正文。
        val result = Space.space(spec(), bodyRemainPx = 300f)
        assertTrue(result.snapped)
        assertEquals(2, result.spaceLines)
        assertEquals(60f, result.spacePx, 0.001f)
        assertFalse(result.squeezed)
        assertFalse(result.starved)
        assertFalse(result.suggestShrinkCharSize)
    }

    @Test
    fun `留白后正文不足压到一行标 squeezed 不判 starved`() {
        // 100px：扣 60 余 40 < 两行正文 60，压到 1 行 30px；余 70 ≥60，解围。
        val result = Space.space(spec(), bodyRemainPx = 100f)
        assertTrue(result.squeezed)
        assertEquals(1, result.spaceLines)
        assertEquals(30f, result.spacePx, 0.001f)
        assertFalse(result.starved)
        assertFalse(result.suggestShrinkCharSize)
    }

    @Test
    fun `压到一行后仍不足标 starved 并给降字号建议`() {
        // 50px：压到 1 行 30px 后余 20 <60，正文喂不饱，建议降题字号。
        val result = Space.space(spec(), bodyRemainPx = 50f)
        assertTrue(result.squeezed)
        assertTrue(result.starved)
        assertTrue(result.suggestShrinkCharSize)
    }

    @Test
    fun `剩余空间非正直接判 starved 零留白`() {
        val result = Space.space(spec(), bodyRemainPx = 0f)
        assertTrue(result.starved)
        assertTrue(result.suggestShrinkCharSize)
        assertEquals(0f, result.spacePx, 0.001f)
    }

    @Test
    fun `坏规格无可信行高返 starved 零留白`() {
        val badSpec = TitleSpec.of(18f, 2f, 200f, 0f, 0f)
        val result = Space.space(badSpec, bodyRemainPx = 300f)
        assertTrue(result.starved)
        assertEquals(0, result.spaceLines)
    }
}
