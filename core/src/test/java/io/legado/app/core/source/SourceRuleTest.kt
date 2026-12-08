package io.legado.app.core.source

import io.legado.app.core.source.rule.RuleExpr
import io.legado.app.core.source.rule.RuleStats
import io.legado.app.core.source.rule.UrlTemplate
import io.legado.app.core.source.rule.parseChain
import io.legado.app.core.source.rule.parseExpr
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 规则层单测（纯 JVM，只用 org.junit，不引 Android / androidx / 协程 / IO）。
 *
 * 覆盖：占位替换与缺失变量、绝对地址判定、四种前缀解析、坏语法降级 Literal、
 * 链分隔与描述、计数单体结合律。每条用例标注「改坏哪条规则会红」。
 */
class SourceRuleTest {

    // —— UrlTemplate ——

    @Test
    fun `单变量占位替换`() {
        val tpl = UrlTemplate("https://example.com/book/{id}")
        assertEquals(
            "https://example.com/book/42",
            tpl.render(mapOf("id" to "42")),
        )
    }

    @Test
    fun `多变量按表替换`() {
        val tpl = UrlTemplate("{host}/book/{id}/chapter/{ch}")
        assertEquals(
            "example.com/book/7/chapter/3",
            tpl.render(mapOf("host" to "example.com", "id" to "7", "ch" to "3")),
        )
    }

    @Test
    fun `缺失变量替换为空串不留花括号`() {
        val tpl = UrlTemplate("https://example.com/{name}?q={q}")
        assertEquals(
            "https://example.com/小说?q=",
            tpl.render(mapOf("name" to "小说")),
        )
    }

    @Test
    fun `missingVars 列出未提供的键`() {
        val tpl = UrlTemplate("/a/{x}/b/{y}?z={z}")
        assertEquals(listOf("x", "z"), tpl.missingVars(mapOf("y" to "1")))
    }

    @Test
    fun `空串值的键不算缺失`() {
        val tpl = UrlTemplate("/{a}/{b}")
        assertTrue(tpl.missingVars(mapOf("a" to "", "b" to "2")).isEmpty())
    }

    @Test
    fun `missingVars 去重并保首次顺序`() {
        val tpl = UrlTemplate("{a}/{b}/{a}/{c}")
        assertEquals(listOf("a", "b", "c"), tpl.missingVars(emptyMap()))
    }

    @Test
    fun `无占位符原文透传`() {
        val tpl = UrlTemplate("https://example.com/static/page")
        assertEquals(
            "https://example.com/static/page",
            tpl.render(emptyMap()),
        )
    }

    @Test
    fun `http 开头判为绝对地址`() {
        assertTrue(UrlTemplate("http://example.com/a").isAbsolute())
    }

    @Test
    fun `https 开头判为绝对地址`() {
        assertTrue(UrlTemplate("https://example.com/a").isAbsolute())
    }

    @Test
    fun `相对路径与协议相对地址不是绝对地址`() {
        assertFalse(UrlTemplate("/book/1").isAbsolute())
        assertFalse(UrlTemplate("//cdn.example.com/a.js").isAbsolute())
        assertFalse(UrlTemplate("").isAbsolute())
    }

    // —— RuleExpr ——

    @Test
    fun `css 前缀解析为 Css 步骤`() {
        val expr = parseExpr("@css:.book-list li")
        assertTrue(expr is RuleExpr.Css)
        assertEquals(".book-list li", (expr as RuleExpr.Css).selector)
    }

    @Test
    fun `json 前缀解析为 Json 步骤`() {
        val expr = parseExpr("@json:list[0].title")
        assertTrue(expr is RuleExpr.Json)
        assertEquals("list[0].title", (expr as RuleExpr.Json).path)
    }

    @Test
    fun `regex 前缀默认组号 0`() {
        val expr = parseExpr("@regex:第(.+)章")
        assertTrue(expr is RuleExpr.Regex)
        expr as RuleExpr.Regex
        assertEquals("第(.+)章", expr.pattern)
        assertEquals(0, expr.group)
    }

    @Test
    fun `regex 后缀组号被解析`() {
        val expr = parseExpr("@regex:title##2")
        assertTrue(expr is RuleExpr.Regex)
        expr as RuleExpr.Regex
        assertEquals("title", expr.pattern)
        assertEquals(2, expr.group)
    }

    @Test
    fun `无前缀按 Literal 直出`() {
        val expr = parseExpr("纯文本内容")
        assertTrue(expr is RuleExpr.Literal)
        assertEquals("纯文本内容", (expr as RuleExpr.Literal).text)
    }

    @Test
    fun `前缀后空 payload 降级 Literal`() {
        val expr = parseExpr("@css:   ")
        assertTrue(expr is RuleExpr.Literal)
    }

    @Test
    fun `未识别前缀降级 Literal 不抛异常`() {
        val expr = parseExpr("@xpath://div")
        assertTrue(expr is RuleExpr.Literal)
        assertEquals("@xpath://div", (expr as RuleExpr.Literal).text)
    }

    @Test
    fun `regex 组号非法降级 Literal`() {
        assertTrue(parseExpr("@regex:a##x") is RuleExpr.Literal)
        assertTrue(parseExpr("@regex:##3") is RuleExpr.Literal)
        assertTrue(parseExpr("@regex:a##-1") is RuleExpr.Literal)
    }

    // —— SelectorChain ——

    @Test
    fun `chain 按双层右箭头分隔多步`() {
        val chain = parseChain("@css:.list >> @json:items >> @regex:name##1")
        assertEquals(3, chain.steps.size)
        assertTrue(chain.steps[0] is RuleExpr.Css)
        assertTrue(chain.steps[1] is RuleExpr.Json)
        assertTrue(chain.steps[2] is RuleExpr.Regex)
    }

    @Test
    fun `chain 空段跳过且 describe 单行可读`() {
        val chain = parseChain("  >> @css:a >>  >> literal 片段 >> ")
        assertEquals(2, chain.steps.size)
        assertEquals("css(a) → literal(literal 片段)", chain.describe())
    }

    // —— RuleStats ——

    @Test
    fun `计数单体 bump 与 merge 逐分量累加`() {
        val stats = RuleStats.ZERO.bump(parsed = 2, degraded = 1).merge(
            RuleStats(3, 4),
        )
        assertEquals(5, stats.parsed)
        assertEquals(5, stats.degraded)
    }

    @Test
    fun `计数单体结合律：归并顺序不改变终值`() {
        val a = RuleStats(1, 2)
        val b = RuleStats(3, 4)
        val c = RuleStats(5, 6)
        val left = (a.merge(b)).merge(c)
        val right = a.merge(b.merge(c))
        assertEquals(left.parsed, right.parsed)
        assertEquals(left.degraded, right.degraded)
        assertEquals(9, left.parsed)
        assertEquals(12, left.degraded)
    }

    @Test
    fun `snapshot 为不可变副本`() {
        val original = RuleStats(2, 3)
        val snap = original.snapshot()
        val bumped = snap.bump(1, 1)
        assertEquals(RuleStats(2, 3), original)
        assertEquals(RuleStats(3, 4), bumped)
    }
}
