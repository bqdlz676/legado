package io.legado.app.core.sourcetpl

import io.legado.app.core.sourcetpl.tplcheck.CheckIssueKind
import io.legado.app.core.sourcetpl.tplcheck.TplChecker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * tplcheck 子包单测（纯 JVM，只用 org.junit）。
 * 覆盖：干净模板通过、未闭合、未定义、合法键放行、非法键、行列坐标、
 * 多问题位置升序、嵌套超限、按类分组、摘要口径。
 */
class TplCheckerTest {

    @Test
    fun `干净模板校验通过`() {
        val report = TplChecker.check("《{{book}}》", setOf("book"))
        assertTrue(report.ok)
        assertEquals(0, report.issueCount)
    }

    @Test
    fun `空模板校验通过`() {
        val report = TplChecker.check("", emptySet())
        assertTrue(report.ok)
        assertEquals("模板校验通过", report.summary)
    }

    @Test
    fun `未闭合占位报 UNCLOSED 并给补全建议`() {
        val report = TplChecker.check("前缀{{book", emptySet())
        assertFalse(report.ok)
        val issues = report.byKind(CheckIssueKind.UNCLOSED)
        assertEquals(1, issues.size)
        assertTrue(issues.first().suggestion.contains("}}"))
    }

    @Test
    fun `未定义键报 UNDEFINED 建议补键`() {
        val report = TplChecker.check("{{ghost}}", setOf("book"))
        val issues = report.byKind(CheckIssueKind.UNDEFINED)
        assertEquals(1, issues.size)
        assertEquals("ghost", issues.first().key)
        assertTrue(issues.first().suggestion.contains("ghost"))
    }

    @Test
    fun `已定义键不报未定义`() {
        val report = TplChecker.check("[{{book}}]", setOf("book"))
        assertEquals(0, report.byKind(CheckIssueKind.UNDEFINED).size)
    }

    @Test
    fun `非法键报 INVALID_KEY`() {
        val report = TplChecker.check("{{bad key}}", emptySet())
        val issues = report.byKind(CheckIssueKind.INVALID_KEY)
        assertEquals(1, issues.size)
        assertTrue(issues.first().suggestion.contains("字母"))
    }

    @Test
    fun `跨行占位行列坐标正确`() {
        val raw = "line1\n{{x}}"
        val report = TplChecker.check(raw, emptySet())
        val issue = report.issues.first()
        assertEquals(2, issue.pos.line)
        assertEquals(1, issue.pos.col)
        assertEquals(6, issue.pos.index)
    }

    @Test
    fun `多问题按原文位置升序`() {
        val report = TplChecker.check("{{u}} {{bad k}} {{m}}", emptySet())
        val indexes = report.issues.map { it.pos.index }
        assertEquals(indexes, indexes.sorted())
        assertEquals(3, report.issueCount)
    }

    @Test
    fun `嵌套超过上限报 DEPTH_OVER`() {
        // 五层开标记套一个 a，内层占位前缀深度为 4，超过 MAX_DEPTH=3。
        val deep = "{{".repeat(5) + "a" + "}}".repeat(5)
        val report = TplChecker.check(deep, emptySet())
        assertTrue(report.byKind(CheckIssueKind.DEPTH_OVER).isNotEmpty())
    }

    @Test
    fun `按类别分组取问题`() {
        val report = TplChecker.check("{{u}} {{bad k}}", emptySet())
        assertEquals(1, report.byKind(CheckIssueKind.UNDEFINED).size)
        assertEquals(1, report.byKind(CheckIssueKind.INVALID_KEY).size)
    }

    @Test
    fun `有问题摘要给出问题数`() {
        val report = TplChecker.check("{{u}}", emptySet())
        assertFalse(report.ok)
        assertTrue(report.summary.contains("1"))
    }

    @Test
    fun `校验不抛异常且不改变入参键集合`() {
        val defined = mutableSetOf("book")
        val before = defined.toSet()
        TplChecker.check("{{book}}", defined)
        assertEquals(before, defined)
    }
}
