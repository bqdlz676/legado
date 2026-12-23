package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [InkSelectionPort] 纯 JVM 单测：不含端口径为唯一规范。
 * 断言基准 = 下游三处一致口径：`length = end - start`、摘录等价 `substring(start, end)`、
 * 回锚等长前置 `end - start == bookText.length`。
 */
class InkSelectionPortTest {

    private val port = InkSelectionPort

    /** 单字选区：start = endExclusive - 1，length 必须为 1（旧含端口径此处 length=0）。 */
    @Test
    fun singleCharSpan_hasLengthOneAndExcerptMatches() {
        val span = InkSelectionPort.BodySpan(2, 3)
        val text = "hello"
        assertEquals(1, span.length)
        assertEquals("l", port.excerpt(text, span))
    }

    /** 末字贴文末：终点 = 文本长度，摘录取到末字且不越界。 */
    @Test
    fun singleCharAtTextEnd_excerptsLastChar() {
        val text = "abc"
        val span = InkSelectionPort.BodySpan(2, 3)
        assertEquals("c", port.excerpt(text, span))
        assertEquals(1, span.length)
    }

    /** 空章：正文为空，摘录为空且区间退化。 */
    @Test
    fun emptyChapter_excerptReturnsEmpty() {
        val text = ""
        val span = InkSelectionPort.BodySpan(0, 0)
        assertEquals("", port.excerpt(text, span))
        assertTrue(port.isDegenerate(span))
    }

    /** 纯空白 / 换行段落：长度非 0，但双参判定为退化（无可高亮文本）。 */
    @Test
    fun pureWhitespaceParagraph_isDegenerate() {
        val text = "   \n\t"
        val span = InkSelectionPort.BodySpan(0, text.length)
        assertTrue(port.isDegenerate(span, text))
        assertFalse(port.isDegenerate(span))
    }

    /** 仅标题、正文为空：标题不进正文下标口径，正文区间仍为空态。 */
    @Test
    fun titleOnlyBody_emptyText_isDegenerate() {
        val text = ""
        val span = InkSelectionPort.BodySpan(0, 0)
        assertTrue(port.isDegenerate(span, text))
        assertEquals("", port.excerpt(text, span))
    }

    /** 整段：摘录与段首起、段末止的 `substring` 一致（段末换行口径不吞）。 */
    @Test
    fun wholeParagraph_excerptKeepsBoundaries() {
        val text = "一二三\n四五六"
        val span = InkSelectionPort.BodySpan(0, 3)
        assertEquals("一二三", port.excerpt(text, span))
        assertEquals(3, span.length)
    }

    /** 逆向区间（起点 > 终点）：含端换算返回 null，不抛异常。 */
    @Test
    fun reversedInclusiveRange_returnsNull() {
        assertNull(port.fromInclusive(5, 2))
    }

    /** 负下标：起点负、终点负、双负均返回 null。 */
    @Test
    fun negativeInclusiveBounds_returnNull() {
        assertNull(port.fromInclusive(-1, 3))
        assertNull(port.fromInclusive(0, -2))
        assertNull(port.fromInclusive(-4, -1))
    }

    /** 越界夹取：起点越过文末收回到文末；终点越过文末收到 bodyLength。 */
    @Test
    fun outOfBoundsClamp_shrinksToBodyLength() {
        val pastStart = port.clamp(InkSelectionPort.BodySpan(8, 20), 5)
        assertTrue(pastStart != null)
        assertEquals(5, pastStart?.start)
        assertEquals(5, pastStart?.endExclusive)

        val pastEnd = port.clamp(InkSelectionPort.BodySpan(0, 10), 5)
        assertTrue(pastEnd != null)
        assertEquals(0, pastEnd?.start)
        assertEquals(5, pastEnd?.endExclusive)
    }

    /** 摘录与原生 `substring` 逐段一致（不含端语义直接对齐）。 */
    @Test
    fun excerpt_matchesPlainSubstring() {
        val text = "落文阅读器测试段落"
        assertEquals(text.substring(0, 2), port.excerpt(text, InkSelectionPort.BodySpan(0, 2)))
        assertEquals(text.substring(3, 7), port.excerpt(text, InkSelectionPort.BodySpan(3, 7)))
    }

    /** 含端 ↔ 不含端往返恒等：fromInclusive 后再 toInclusive 还原原含端对。 */
    @Test
    fun inclusiveExclusive_roundTripIdentity() {
        val span = port.fromInclusive(1, 4)
        assertTrue(span != null)
        val exclusive = span
        assertEquals(InkSelectionPort.BodySpan(1, 5), exclusive)
        assertEquals(Pair(1, 4), exclusive?.let { port.toInclusive(it) })
    }

    /** 含端单字：换算后终点 = 起点 + 1，长度 1。 */
    @Test
    fun fromInclusive_singleChar_yieldsExclusiveEnd() {
        val span = port.fromInclusive(2, 2)
        assertTrue(span != null)
        assertEquals(2, span?.start)
        assertEquals(3, span?.endExclusive)
        assertEquals(1, span?.length)
    }

    /** 负 bodyLength：clamp 返回 null，不抛异常。 */
    @Test
    fun clampNegativeBodyLength_returnsNull() {
        assertNull(port.clamp(InkSelectionPort.BodySpan(0, 2), -1))
    }

    /** 端越界摘录返回空串，不抛 `IndexOutOfBoundsException`。 */
    @Test
    fun excerptOutOfBounds_returnsEmptyWithoutThrowing() {
        val text = "abc"
        assertEquals("", port.excerpt(text, InkSelectionPort.BodySpan(100, 200)))
    }

    /** 非空白正文：双参判定非退化。 */
    @Test
    fun nonBlankParagraph_notDegenerate() {
        val text = "正文内容"
        val span = InkSelectionPort.BodySpan(0, 4)
        assertFalse(port.isDegenerate(span, text))
    }

    /** 零长度区间：下标判定即退化，length = 0。 */
    @Test
    fun degenerateZeroLengthSpan_isDegenerate() {
        val span = InkSelectionPort.BodySpan(3, 3)
        assertTrue(port.isDegenerate(span))
        assertEquals(0, span.length)
    }
}
