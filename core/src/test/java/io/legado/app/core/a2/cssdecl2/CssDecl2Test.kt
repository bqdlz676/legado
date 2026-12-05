package io.legado.app.core.a2.cssdecl2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * cssdecl2 三件（CssDecl2 / CssGuard2 / CssDeclStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：分号切段与冒号配对；注释剥离；括号 / 引号内分号保护；
 * 重复属性末次生效；非法段下标留痕；空值推定；统计分项对账。
 */
class CssDecl2Test {

    /** 正常：两条声明直出，属性值精确配对，块级 PLAIN。 */
    @Test
    fun plainTwoDecls() {
        val block = CssDecl2.parse("a:b;c:d")
        assertEquals(2, block.declarations.size)
        assertEquals("a", block.declarations[0].property)
        assertEquals("b", block.declarations[0].value)
        assertEquals("c", block.declarations[1].property)
        assertEquals("d", block.declarations[1].value)
        assertEquals(CssMark2.PLAIN, block.mark)
    }

    /** 正常：属性名与值两侧空白均被裁掉。 */
    @Test
    fun plainWhitespaceTrimmed() {
        val block = CssDecl2.parse(" margin : 10px ;")
        assertEquals(1, block.declarations.size)
        assertEquals("margin", block.declarations[0].property)
        assertEquals("10px", block.declarations[0].value)
    }

    /** 正常：完整注释整段剥离，注释条数计入画像。 */
    @Test
    fun commentStripped() {
        val block = CssDecl2.parse("/* hide this */ color: red;")
        assertEquals(1, block.commentCount)
        assertEquals(1, block.declarations.size)
        assertEquals("color", block.declarations[0].property)
        assertEquals("red", block.declarations[0].value)
        assertFalse(block.declarations[0].raw.contains("hide"))
    }

    /** 边界：圆括号内分号受保护，不切段，值原样保留。 */
    @Test
    fun protectedSemicolonInParens() {
        val block = CssDecl2.parse("font: calc(10px; 2em);")
        assertEquals(1, block.declarations.size)
        assertEquals(1, block.protectedSemicolonCount)
        assertEquals("calc(10px; 2em)", block.declarations[0].value)
    }

    /** 边界：双引号串内分号受保护，引号原样留在值中。 */
    @Test
    fun protectedSemicolonInQuotes() {
        val block = CssDecl2.parse("content: \"a;b\";")
        assertEquals(1, block.declarations.size)
        assertEquals(1, block.protectedSemicolonCount)
        assertEquals("\"a;b\"", block.declarations[0].value)
    }

    /** 正常：同属性重复，末次生效；早先条目记 CLAMPED 并附覆盖原因。 */
    @Test
    fun duplicatePropertyLaterWins() {
        val block = CssDecl2.parse("a:1;a:2")
        assertEquals(2, block.declarations.size)
        assertEquals(CssMark2.CLAMPED, block.declarations[0].mark)
        assertEquals("superseded-by-later", block.declarations[0].reason)
        assertEquals(CssMark2.PLAIN, block.declarations[1].mark)
        assertEquals(1, block.duplicateCount)
        assertEquals(CssOverride2("a", 0, 1), block.overrides[0])
        assertEquals("2", block.effective()["a"])
    }

    /** 正常：三连重复覆盖两次，生效值为末次。 */
    @Test
    fun duplicateThreeTimes() {
        val block = CssDecl2.parse("x:1;x:2;x:3")
        assertEquals(2, block.duplicateCount)
        assertEquals(CssOverride2("x", 0, 1), block.overrides[0])
        assertEquals(CssOverride2("x", 1, 2), block.overrides[1])
        assertEquals("3", block.effective()["x"])
        assertEquals(CssMark2.CLAMPED, block.declarations[0].mark)
        assertEquals(CssMark2.CLAMPED, block.declarations[1].mark)
        assertEquals(CssMark2.PLAIN, block.declarations[2].mark)
    }

    /** 边界：空值声明按空值保留，记 ASSUMED 并附 empty-value 原因。 */
    @Test
    fun emptyValueAssumed() {
        val block = CssDecl2.parse("a:")
        assertEquals(1, block.declarations.size)
        assertEquals("", block.declarations[0].value)
        assertEquals(CssMark2.ASSUMED, block.declarations[0].mark)
        assertEquals("empty-value", block.declarations[0].reason)
    }

    /** 非法：整段无冒号，下标 0 留痕，原因 missing-colon。 */
    @Test
    fun missingColonInvalid() {
        val block = CssDecl2.parse("abc")
        assertEquals(1, block.declarations.size)
        assertEquals(CssMark2.INVALID, block.declarations[0].mark)
        assertEquals("missing-colon", block.declarations[0].reason)
        assertEquals(0, block.declarations[0].index)
        assertEquals(CssMark2.INVALID, block.mark)
    }

    /** 非法：连续分号产生空段，占号但不丢弃，原因 empty-decl。 */
    @Test
    fun emptySegmentInvalid() {
        val block = CssDecl2.parse("a:1;;b:2")
        assertEquals(3, block.declarations.size)
        assertEquals(1, block.declarations[1].index)
        assertEquals(CssMark2.INVALID, block.declarations[1].mark)
        assertEquals("empty-decl", block.declarations[1].reason)
        assertEquals("1", block.effective()["a"])
        assertEquals("2", block.effective()["b"])
    }

    /** 非法：冒号前属性名为空，原因 empty-property。 */
    @Test
    fun emptyPropertyInvalid() {
        val block = CssDecl2.parse(":v")
        assertEquals(1, block.declarations.size)
        assertEquals(CssMark2.INVALID, block.declarations[0].mark)
        assertEquals("empty-property", block.declarations[0].reason)
    }

    /** 非法：纯空白块无声明，整体 INVALID。 */
    @Test
    fun invalidBlankBlock() {
        val block = CssDecl2.parse("   ")
        assertTrue(block.declarations.isEmpty())
        assertEquals(CssMark2.INVALID, block.mark)
    }

    /** 边界：注释未闭合按截尾推定，块级 ASSUMED；注释前的声明照常保留。 */
    @Test
    fun unterminatedCommentAssumed() {
        val block = CssDecl2.parse("a:1/* oops")
        assertEquals(1, block.commentCount)
        assertEquals(1, block.declarations.size)
        assertEquals("a", block.declarations[0].property)
        assertEquals(CssMark2.ASSUMED, block.mark)
    }

    /** 边界：方括号内分号受保护；花括号深度一并跟踪。 */
    @Test
    fun bracketDepthProtects() {
        val block = CssDecl2.parse("background: url(x[1;2]); color: red")
        assertEquals(1, block.protectedSemicolonCount)
        assertEquals(2, block.declarations.size)
        assertEquals("red", block.declarations[1].value)
    }

    /** 正常：累加器对账三态分桶、覆盖次数、注释与保护分号；Empty 全零。 */
    @Test
    fun statsRecorderSnapshotAndEmptyBaseline() {
        val good = CssDecl2.parse("a:1;b:2")
        val bad = CssDecl2.parse("a:9;a:8;c:;x")
        val recorder = CssDeclStats2Recorder()
        recorder.recordDoc(good)
        recorder.recordDoc(bad)
        val stats = recorder.snapshot()
        assertEquals(2, stats.rounds)
        assertEquals(2 + 4, stats.declCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(1, stats.assumedCount)
        assertEquals(1, stats.clampedCount)
        assertEquals(1, stats.duplicateCount)
        assertEquals(0, stats.commentCount)
        assertEquals(CssDeclStats2.Empty, CssDeclStats2.snapshot(0, 0, 0, 0, 0, 0, 0, 0))
    }
}
