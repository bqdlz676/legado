package io.legado.app.core.a2.glob2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * glob2 三件（Glob2 / Glob2Token / Glob2Stats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：字面全等；段内 `*`；`?`；字符类列举 / 范围 / 否定；
 * 跨段 `**`；大小写开关；根锚定；贪心回溯钳制；未闭合类字面收口；空模式推定；非法输入。
 */
class Glob2Test {

    /** 正例：字面量全等命中，回执 PLAIN。 */
    @Test
    fun literalExact() {
        val r = Glob2.match("book", "book")
        assertTrue(r.matched)
        assertEquals(Glob2Mark.PLAIN, r.mark)
        assertEquals("book", r.matchedText)
    }

    /** 正例：段内 `*` 吞掉整段后缀，无回退，回执 PLAIN。 */
    @Test
    fun starWithinSegment() {
        val r = Glob2.match("b*", "book")
        assertTrue(r.matched)
        assertEquals(Glob2Mark.PLAIN, r.mark)
        assertEquals("book", r.matchedText)
    }

    /** 正例：`?` 匹配单个非分隔符字符。 */
    @Test
    fun qmarkSingleChar() {
        val r = Glob2.match("b?ok", "book")
        assertTrue(r.matched)
        assertEquals(Glob2Mark.PLAIN, r.mark)
    }

    /** 正例：列举字符类命中首字符；不在列举内不命中。 */
    @Test
    fun charClassLiteral() {
        assertTrue(Glob2.match("[bc]ook", "book").matched)
        assertTrue(Glob2.match("[bc]ook", "cook").matched)
        assertFalse(Glob2.match("[bc]ook", "dook").matched)
    }

    /** 正例：范围字符类按闭区间判定；数字范围不命中字母。 */
    @Test
    fun charClassRange() {
        assertTrue(Glob2.match("[a-z]ook", "book").matched)
        assertFalse(Glob2.match("[0-9]ook", "book").matched)
    }

    /** 正例：否定字符类取反；字母被否定后不命中。 */
    @Test
    fun charClassNegated() {
        assertTrue(Glob2.match("[!0-9]ook", "book").matched)
        assertFalse(Glob2.match("[!a-z]ook", "book").matched)
    }

    /** 正例：独立成段的 `**` 跨任意数量路径段。 */
    @Test
    fun starStarCrossSegments() {
        val r = Glob2.match("**/draft.txt", "a/b/draft.txt")
        assertTrue(r.matched)
        assertEquals(Glob2Mark.PLAIN, r.mark)
    }

    /** 边界：大小写开关关闭后字母归一比较；敏感时不命中。 */
    @Test
    fun caseInsensitiveSwitch() {
        val loose = Glob2.match("Book", "book", caseSensitive = false)
        assertTrue(loose.matched)
        assertEquals("book", loose.matchedText)
        val strict = Glob2.match("Book", "book", caseSensitive = true)
        assertFalse(strict.matched)
    }

    /** 正例：多段模式段对齐；后缀通配贪心失败回退，回执 CLAMPED。 */
    @Test
    fun multiSegmentPattern() {
        val r = Glob2.match("docs/*.txt", "docs/note.txt")
        assertTrue(r.matched)
        assertEquals(Glob2Mark.CLAMPED, r.mark)
        assertFalse(Glob2.match("docs/*.txt", "docs/note.md").matched)
    }

    /** 边界：空模式只推定匹配空串；对非空文本不命中，回执 ASSUMED。 */
    @Test
    fun emptyPatternAssumed() {
        val empty = Glob2.match("", "")
        assertTrue(empty.matched)
        assertEquals(Glob2Mark.ASSUMED, empty.mark)
        assertEquals("", empty.matchedText)
        val nonEmpty = Glob2.match("", "a")
        assertFalse(nonEmpty.matched)
        assertEquals(Glob2Mark.ASSUMED, nonEmpty.mark)
        assertNull(nonEmpty.matchedText)
    }

    /** 边界：`*` 允许吞零字符；`a*b` 对 `ab` 直接命中无回退。 */
    @Test
    fun starMatchesEmpty() {
        val r = Glob2.match("a*b", "ab")
        assertTrue(r.matched)
        assertEquals(Glob2Mark.PLAIN, r.mark)
    }

    /** 边界：模式带前导斜杠锚定根；相对路径文本不命中。 */
    @Test
    fun anchoredRoot() {
        assertTrue(Glob2.match("/a/b", "/a/b").matched)
        assertFalse(Glob2.match("/a/b", "a/b").matched)
    }

    /** 边界：`*` 贪心吞段后失败，回退逐字符重试成功，回执 CLAMPED。 */
    @Test
    fun backtrackClamped() {
        val r = Glob2.match("a*b", "axxb")
        assertTrue(r.matched)
        assertEquals(Glob2Mark.CLAMPED, r.mark)
        assertEquals("axxb", r.matchedText)
    }

    /** 边界：未闭合字符类按字面量 `[` 收口，回执 CLAMPED。 */
    @Test
    fun unclosedClassClamped() {
        val r = Glob2.match("[abc", "[abc")
        assertTrue(r.matched)
        assertEquals(Glob2Mark.CLAMPED, r.mark)
    }

    /** 非法：空白模式判 INVALID；文本含 NUL 控制符判 INVALID，回执不命中。 */
    @Test
    fun invalidInputs() {
        val blank = Glob2.match("   ", "x")
        assertFalse(blank.matched)
        assertEquals(Glob2Mark.INVALID, blank.mark)
        assertNull(blank.matchedText)
        val nul = Glob2.match("a", "a\u0000b")
        assertFalse(nul.matched)
        assertEquals(Glob2Mark.INVALID, nul.mark)
    }
}
