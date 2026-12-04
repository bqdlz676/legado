package io.legado.app.core.a2.srcrule2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * srcrule2 三件（Expr / Pick / RuleStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：@css/@xpath/正则三类前缀识别，未知前缀与空表达式标
 * invalid；取值分首个非空与全量两模式，全空标 emptyHit；统计支路次数与标记计数逐项
 * 对账。每条用例标注「改坏哪条规则会让它红」。
 */
class Srcrule2Test {

    /** 正常：@css 前缀识别为 CSS 支路，体去空白保留。 */
    @Test
    fun cssPrefixRecognized() {
        val expr = ExprParser.parse("@css .book-title")
        assertEquals(ExprKind.CSS, expr.kind)
        assertEquals(".book-title", expr.body)
        assertFalse(expr.invalid)
    }

    /** 正常：@xpath 前缀识别为 XPath 支路。 */
    @Test
    fun xpathPrefixRecognized() {
        val expr = ExprParser.parse("@xpath //h1/text()")
        assertEquals(ExprKind.XPATH, expr.kind)
        assertEquals("//h1/text()", expr.body)
        assertFalse(expr.invalid)
    }

    /** 正常：无前缀裸串收口为正则支路。 */
    @Test
    fun bareExpressionIsRegex() {
        val expr = ExprParser.parse("chapter\\d+")
        assertEquals(ExprKind.REGEX, expr.kind)
        assertEquals("chapter\\d+", expr.body)
        assertFalse(expr.invalid)
    }

    /** 正常：显式 @regex 前缀同样归正则支路。 */
    @Test
    fun explicitRegexPrefixRecognized() {
        val expr = ExprParser.parse("@regex \\d+")
        assertEquals(ExprKind.REGEX, expr.kind)
        assertEquals("\\d+", expr.body)
        assertFalse(expr.invalid)
    }

    /** 非法：未登记前缀标 INVALID，留未知前缀原因。 */
    @Test
    fun unknownPrefixMarkedInvalid() {
        val expr = ExprParser.parse("@foo bar")
        assertEquals(ExprKind.INVALID, expr.kind)
        assertTrue(expr.invalid)
        assertTrue(expr.reason.startsWith("未知前缀"))
    }

    /** 非法：空表达式拒收，标 invalid。 */
    @Test
    fun emptyExpressionRejected() {
        val expr = ExprParser.parse("")
        assertTrue(expr.invalid)
        assertEquals("空表达式", expr.reason)
    }

    /** 非法：纯空白表达式按空口径拒收。 */
    @Test
    fun blankExpressionRejected() {
        val expr = ExprParser.parse("   ")
        assertTrue(expr.invalid)
        assertEquals("空表达式", expr.reason)
    }

    /** 非法：已识别前缀但后面缺有效体，判 invalid。 */
    @Test
    fun prefixWithoutBodyMarkedInvalid() {
        val expr = ExprParser.parse("@css ")
        assertTrue(expr.invalid)
        assertEquals("前缀后缺体", expr.reason)
    }

    /** 正常：冒号作分隔符与空格分隔同口径。 */
    @Test
    fun colonSeparatorAccepted() {
        val expr = ExprParser.parse("@css:.title")
        assertEquals(ExprKind.CSS, expr.kind)
        assertEquals(".title", expr.body)
    }

    /** 正常：首个非空模式跳过前导空白候选，取第一条可见值。 */
    @Test
    fun firstNonEmptySkipsBlanks() {
        val result = Picker.pick(listOf("", "  ", "第一", "第二"), PickMode.FIRST_NON_EMPTY)
        assertFalse(result.emptyHit)
        assertEquals(listOf("第一"), result.values)
    }

    /** 正常：全量模式保留全部非空候选。 */
    @Test
    fun allModeKeepsEveryNonBlank() {
        val result = Picker.pick(listOf("甲", "", "乙"), PickMode.ALL)
        assertFalse(result.emptyHit)
        assertEquals(listOf("甲", "乙"), result.values)
    }

    /** 兜底：候选全空白标 emptyHit，返回空列表。 */
    @Test
    fun allBlankCandidatesEmptyHit() {
        val result = Picker.pick(listOf(" ", ""), PickMode.ALL)
        assertTrue(result.emptyHit)
        assertTrue(result.values.isEmpty())
    }

    /** 兜底：空候选列表标 emptyHit，不抛越界。 */
    @Test
    fun emptyCandidateListEmptyHit() {
        val result = Picker.pick(emptyList(), PickMode.FIRST_NON_EMPTY)
        assertTrue(result.emptyHit)
        assertTrue(result.values.isEmpty())
    }

    /** 对账：统计器计入支路次数、invalid 与 emptyHit，快照逐项核对。 */
    @Test
    fun statsCountBranchesAndMarks() {
        val recorder = RuleStatsRecorder()
        recorder.record(ExprParser.parse("@css .a"))
        recorder.record(ExprParser.parse("@xpath //b"))
        recorder.record(ExprParser.parse("c.*"))
        recorder.record(ExprParser.parse("@foo d"))
        recorder.record(Picker.pick(emptyList(), PickMode.ALL))
        val stats = recorder.snapshot()
        assertEquals(4L, stats.parsedCount)
        assertEquals(1L, stats.cssCount)
        assertEquals(1L, stats.xpathCount)
        assertEquals(1L, stats.regexCount)
        assertEquals(1L, stats.invalidCount)
        assertEquals(1L, stats.emptyHitCount)
    }

    /** 兜底：无记录统计快照归零，与空基线一致。 */
    @Test
    fun emptyRecorderMatchesBaseline() {
        assertEquals(RuleStats.Empty, RuleStatsRecorder().snapshot())
    }
}
