package io.legado.app.core.quoteshare

import io.legado.app.core.quoteshare.clip.ClipOverlapGuard
import io.legado.app.core.quoteshare.clip.ClipQuoteBridge
import io.legado.app.core.quoteshare.clip.ClipRange
import io.legado.app.core.quoteshare.clip.ClipSnapper
import io.legado.app.core.quoteshare.quote.QuoteCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 选区吸附子包测试：覆盖句末吸附、边界夹紧、重叠拒绝、区间合法性、桥接重切。
 * 仅使用 org.junit.Test 与 org.junit.Assert.*，不依赖 Android 与运行时时钟。
 */
class ClipSnapperTest {

    @Test
    fun `snap end to nearest preceding sentence end`() {
        val range = ClipSnapper.snap("第一句。第二句！", 0, 6, listOf(3, 7))
        assertEquals(0, range.start)
        assertEquals(3, range.end)
    }

    @Test
    fun `snap keeps original end when no sentence end available`() {
        val range = ClipSnapper.snap("abcdef", 1, 4, listOf())
        assertEquals(1, range.start)
        assertEquals(4, range.end)
    }

    @Test
    fun `snap clamps out of range offsets`() {
        val range = ClipSnapper.snap("abc", -3, 99, listOf())
        assertEquals(0, range.start)
        assertEquals(3, range.end)
    }

    @Test
    fun `snap end below start falls back to start`() {
        val range = ClipSnapper.snap("abcdef", 5, 2, listOf(1))
        assertEquals(5, range.start)
        assertEquals(5, range.end)
    }

    @Test
    fun `valid non-overlapping range passes guard`() {
        val range = ClipRange(10, 20)
        val reserved = listOf(ClipRange(0, 5), ClipRange(21, 30))
        assertNotNull(ClipOverlapGuard.check(range, reserved))
    }

    @Test
    fun `overlapping range rejected`() {
        val range = ClipRange(4, 12)
        val reserved = listOf(ClipRange(0, 5))
        assertNull(ClipOverlapGuard.check(range, reserved))
    }

    @Test
    fun `adjacent range is not overlapping`() {
        val range = ClipRange(5, 10)
        val reserved = listOf(ClipRange(0, 5))
        assertNotNull(ClipOverlapGuard.check(range, reserved))
    }

    @Test
    fun `invalid range rejected by guard`() {
        assertNull(ClipOverlapGuard.check(ClipRange(6, 3), listOf()))
    }

    @Test
    fun `clip range validity rules`() {
        assertTrue(ClipRange(0, 3).isValid())
        assertFalse(ClipRange(-1, 3).isValid())
        assertFalse(ClipRange(3, 3).isValid())
    }

    @Test
    fun `bridge overrides offsets and reslices text`() {
        val card = QuoteCard("id", "书", "作者", "春眠不觉晓", "章", 0, 5)
        val bridged = ClipQuoteBridge.toCard(ClipRange(1, 4), card)
        assertEquals(1, bridged.startOffset)
        assertEquals(4, bridged.endOffset)
        assertEquals("眠不觉", bridged.text)
    }

    @Test
    fun `bridge clamps range to card text length`() {
        val card = QuoteCard("id", "书", "作者", "abc", "章", 0, 3)
        val bridged = ClipQuoteBridge.toCard(ClipRange(-2, 99), card)
        assertEquals(0, bridged.startOffset)
        assertEquals(3, bridged.endOffset)
        assertEquals("abc", bridged.text)
    }
}
