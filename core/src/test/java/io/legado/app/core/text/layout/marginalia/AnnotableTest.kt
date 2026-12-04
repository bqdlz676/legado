package io.legado.app.core.text.layout.marginalia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 批注落位单测：外侧够、移内侧、排天头，以及宽度非法回落。纯 JVM 夹具。
 */
class AnnotableTest {

    // ⑩a 外侧留白够宽 → fits。
    @Test
    fun `enough outer margin fits annotation outside`() {
        val ratio = MarginRatio(outer = 0.20f, inner = 0.10f, top = 0f, bottom = 0f)
        val rect = CoreRect(x = 60f, y = 0f, w = 210f, h = 300f)
        val result = Annotable.annotable(rect, ratio, minNoteWidth = 24f)
        assertEquals(AnnotableFit.FITS, result.fit)
        assertFalse(result.invalid)
    }

    // ⑩b 外侧不够、内侧有空间 → shiftInner。
    @Test
    fun `outer tight but inner room shifts annotation inward`() {
        val ratio = MarginRatio(outer = 0.05f, inner = 0.20f, top = 0f, bottom = 0f)
        val rect = CoreRect(x = 15f, y = 0f, w = 225f, h = 300f)
        val result = Annotable.annotable(rect, ratio, minNoteWidth = 24f)
        assertEquals(AnnotableFit.SHIFT_INNER, result.fit)
        assertFalse(result.invalid)
    }

    // ⑩c 两侧都不够 → stackTop 改排天头横排。
    @Test
    fun `neither side fits stacks annotation on top head`() {
        val ratio = MarginRatio(outer = 0.05f, inner = 0.05f, top = 0f, bottom = 0f)
        val rect = CoreRect(x = 15f, y = 0f, w = 270f, h = 300f)
        val result = Annotable.annotable(rect, ratio, minNoteWidth = 24f)
        assertEquals(AnnotableFit.STACK_TOP, result.fit)
        assertFalse(result.invalid)
    }

    // 批注最小宽 ≤0 判 invalid，回落默认宽度后照常判定。
    @Test
    fun `invalid note width falls back to default`() {
        val ratio = MarginRatio(outer = 0.20f, inner = 0.10f, top = 0f, bottom = 0f)
        val rect = CoreRect(x = 60f, y = 0f, w = 210f, h = 300f)
        val result = Annotable.annotable(rect, ratio, minNoteWidth = -5f)
        assertTrue(result.invalid)
        assertEquals(AnnotableFit.FITS, result.fit)
    }
}
