package io.legado.app.core.text.layout.sidenote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 槽位溢出裁决单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单 ⑩b：溢出条目数 / 总溢出高度 / 最大单条溢出；零溢出标 fits；总溢出超页高一半标
 * heavy；pageH ≤0 判 invalid 返全溢出；附空列表返 Empty。
 */
class OverflowTest {

    private fun slot(id: String, top: Float, bottom: Float, side: NoteSide = NoteSide.LEFT) =
        Slot(
            noteId = id,
            side = side,
            anchorLine = 0,
            anchorChar = 0,
            topPx = top,
            bottomPx = bottom,
            heightPx = bottom - top,
            demandWidthPx = 40f,
            spill = false,
            tooWide = false,
        )

    // 零溢出：标 fits，计数 / 总高 / 最大单条全 0，不标 heavy。
    @Test
    fun `zero overflow flagged fits`() {
        val slots = listOf(slot("a", 0f, 40f), slot("b", 40f, 80f))
        val result = OverflowResult.overflow(slots, pageH = 500f)

        assertEquals(0, result.overflowCount)
        assertEquals(0f, result.totalOverflowHeightPx, 1e-6f)
        assertEquals(0f, result.maxSingleOverflowPx, 1e-6f)
        assertTrue(result.fits)
        assertFalse(result.heavy)
        assertFalse(result.invalid)
    }

    // 部分越界：只计越出段高度；未过半页不标 heavy。
    @Test
    fun `partial overflow counts exceeded height only`() {
        val slots = listOf(slot("a", 0f, 60f), slot("b", 60f, 130f))
        val result = OverflowResult.overflow(slots, pageH = 100f)

        assertEquals(1, result.overflowCount)
        assertEquals(30f, result.totalOverflowHeightPx, 1e-6f)
        assertEquals(30f, result.maxSingleOverflowPx, 1e-6f)
        assertFalse(result.fits)
        assertFalse(result.heavy)
    }

    // 总溢出超页高一倍一半：标 heavy，说明该改版式而非微调字号。
    @Test
    fun `overflow over half page flagged heavy`() {
        val slots = listOf(slot("a", 0f, 200f))
        val result = OverflowResult.overflow(slots, pageH = 100f)

        assertEquals(1, result.overflowCount)
        assertEquals(100f, result.totalOverflowHeightPx, 1e-6f)
        assertEquals(100f, result.maxSingleOverflowPx, 1e-6f)
        assertFalse(result.fits)
        assertTrue(result.heavy)
    }

    // pageH ≤0：判 invalid，全部槽位按越界兜底，不静默当 fits。
    @Test
    fun `nonpositive page height judges invalid with full overflow`() {
        val slots = listOf(slot("a", 0f, 40f), slot("b", 40f, 100f))
        val result = OverflowResult.overflow(slots, pageH = 0f)

        assertTrue(result.invalid)
        assertFalse(result.fits)
        assertEquals(2, result.overflowCount)
        assertEquals(100f, result.totalOverflowHeightPx, 1e-6f)
        assertEquals(60f, result.maxSingleOverflowPx, 1e-6f)
    }

    // 空列表返 Empty：容得下、无溢出、页高合法。
    @Test
    fun `empty slots return empty result`() {
        val result = OverflowResult.overflow(emptyList(), pageH = 300f)
        assertTrue(result.fits)
        assertFalse(result.heavy)
        assertFalse(result.invalid)
        assertEquals(0, result.overflowCount)
    }
}
