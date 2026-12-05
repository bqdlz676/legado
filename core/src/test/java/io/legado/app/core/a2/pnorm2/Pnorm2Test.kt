package io.legado.app.core.a2.pnorm2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * pnorm2 三件（Pnorm2 / Pnorm2Fold / Pnorm2Stats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：原样通过；`.` 折叠；`..` 弹出；重复分隔符压缩；
 * 绝对路径前缀保留；尾部分隔符开关；根路径；空输入推定；越根夹取；NUL 非法。
 */
class Pnorm2Test {

    /** 正例：无折叠段路径原样通过，段序列与输入一致。 */
    @Test
    fun plainPassthrough() {
        val r = Pnorm2.normalize("a/b/c")
        assertEquals("a/b/c", r.normalized)
        assertEquals(listOf("a", "b", "c"), r.segments)
        assertEquals(Pnorm2Mark.PLAIN, r.mark)
        assertFalse(r.absolute)
        assertFalse(r.escapedRoot)
    }

    /** 正例：`.` 段折叠丢弃，不改变其余段次序。 */
    @Test
    fun dotFold() {
        val r = Pnorm2.normalize("a/./b")
        assertEquals("a/b", r.normalized)
        assertEquals(listOf("a", "b"), r.segments)
        assertEquals(Pnorm2Mark.PLAIN, r.mark)
    }

    /** 正例：`..` 弹出上一段，父段被折叠。 */
    @Test
    fun parentFold() {
        val r = Pnorm2.normalize("a/b/../c")
        assertEquals("a/c", r.normalized)
        assertEquals(listOf("a", "c"), r.segments)
    }

    /** 正例：连续重复分隔符压成单个 `/`。 */
    @Test
    fun duplicateSeparators() {
        val r = Pnorm2.normalize("a//b///c")
        assertEquals("a/b/c", r.normalized)
        assertEquals(listOf("a", "b", "c"), r.segments)
    }

    /** 正例：前导斜杠保留，标记绝对路径。 */
    @Test
    fun absolutePrefixKept() {
        val r = Pnorm2.normalize("/a/b")
        assertEquals("/a/b", r.normalized)
        assertTrue(r.absolute)
        assertEquals(Pnorm2Mark.PLAIN, r.mark)
    }

    /** 正例：多个 `..` 逐级回退，跨两段后落到剩余段。 */
    @Test
    fun multipleParentSegments() {
        val r = Pnorm2.normalize("a/b/c/../../d")
        assertEquals("a/d", r.normalized)
        assertEquals(listOf("a", "d"), r.segments)
    }

    /** 边界：尾部分隔符由开关保留；关闭时去除。 */
    @Test
    fun trailingSlashKeptBySwitch() {
        val kept = Pnorm2.normalize("a/b/", keepTrailingSlash = true)
        assertEquals("a/b/", kept.normalized)
        val dropped = Pnorm2.normalize("a/b/", keepTrailingSlash = false)
        assertEquals("a/b", dropped.normalized)
    }

    /** 边界：根路径归一后仍为单个 `/`。 */
    @Test
    fun rootPathStaysSlash() {
        val r = Pnorm2.normalize("/")
        assertEquals("/", r.normalized)
        assertTrue(r.absolute)
        assertEquals(Pnorm2Mark.PLAIN, r.mark)
    }

    /** 边界：空输入推定态，回执空基线。 */
    @Test
    fun emptyAssumed() {
        val r = Pnorm2.normalize("")
        assertEquals("", r.normalized)
        assertTrue(r.segments.isEmpty())
        assertEquals(Pnorm2Mark.ASSUMED, r.mark)
    }

    /** 边界：绝对路径 `..` 越根夹取到根，留痕 CLAMPED。 */
    @Test
    fun escapeRootAbsolute() {
        val r = Pnorm2.normalize("/../a")
        assertEquals("/a", r.normalized)
        assertEquals(Pnorm2Mark.CLAMPED, r.mark)
        assertTrue(r.escapedRoot)
        assertTrue(r.absolute)
    }

    /** 边界：相对路径连续 `..` 越根，夹取后保留剩余段。 */
    @Test
    fun escapeRootRelative() {
        val r = Pnorm2.normalize("../../a")
        assertEquals("a", r.normalized)
        assertEquals(Pnorm2Mark.CLAMPED, r.mark)
        assertTrue(r.escapedRoot)
    }

    /** 边界：先入栈一段再连续两次 `..`，第二次越根夹取。 */
    @Test
    fun parentBeyondRelative() {
        val r = Pnorm2.normalize("a/../../b")
        assertEquals("b", r.normalized)
        assertEquals(Pnorm2Mark.CLAMPED, r.mark)
        assertTrue(r.escapedRoot)
    }

    /** 边界：单独 `.` 折叠后相对路径为空；绝对根上的 `.` 归一为 `/`。 */
    @Test
    fun singleDotCollapses() {
        val rel = Pnorm2.normalize(".")
        assertEquals("", rel.normalized)
        val abs = Pnorm2.normalize("/.")
        assertEquals("/", abs.normalized)
        assertTrue(abs.absolute)
    }

    /** 非法：含 NUL 控制符判 INVALID，回执原串不折叠。 */
    @Test
    fun nulInvalid() {
        val r = Pnorm2.normalize("a\u0000b")
        assertEquals("a\u0000b", r.normalized)
        assertEquals(Pnorm2Mark.INVALID, r.mark)
        assertTrue(r.segments.isEmpty())
    }

    /** 边界：纯分隔符串压缩为根路径 `/`，属正常压缩不判越根。 */
    @Test
    fun slashesOnlyCompress() {
        val r = Pnorm2.normalize("///")
        assertEquals("/", r.normalized)
        assertEquals(Pnorm2Mark.PLAIN, r.mark)
        assertTrue(r.absolute)
    }
}
