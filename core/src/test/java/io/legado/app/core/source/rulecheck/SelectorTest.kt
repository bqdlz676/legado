package io.legado.app.core.source.rulecheck

import io.legado.app.core.source.rulecheck.selector.SelectorCause
import io.legado.app.core.source.rulecheck.selector.SelectorKind
import io.legado.app.core.source.rulecheck.selector.SelectorReducer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 选择器口径归约单测（纯 JVM，只用 org.junit，不引 Android / androidx / 协程 / IO）。
 * 四类前缀识别、别名、大小写、未知前缀/空主体/无前缀兜底与留痕口径。
 */
class SelectorTest {

    @Test
    fun `css 前缀归一`() {
        val report = SelectorReducer.reduce("@css:.list li")
        assertEquals(SelectorKind.CSS, report.expr.kind)
        assertEquals(".list li", report.expr.body)
        assertEquals(SelectorCause.OK, report.expr.cause)
    }

    @Test
    fun `xpath 前缀归一`() {
        val report = SelectorReducer.reduce("@xpath://div[@id='main']")
        assertEquals(SelectorKind.XPATH, report.expr.kind)
        assertEquals("//div[@id='main']", report.expr.body)
    }

    @Test
    fun `regex 前缀归一`() {
        val report = SelectorReducer.reduce("@regex:第(.+)章")
        assertEquals(SelectorKind.REGEX, report.expr.kind)
        assertEquals("第(.+)章", report.expr.body)
    }

    @Test
    fun `jsonpath 前缀归一`() {
        val report = SelectorReducer.reduce("@jsonpath:\$.items[0].title")
        assertEquals(SelectorKind.JSONPATH, report.expr.kind)
        assertEquals("\$.items[0].title", report.expr.body)
    }

    @Test
    fun `json 别名同归 JSONPATH`() {
        val report = SelectorReducer.reduce("@json:list")
        assertEquals(SelectorKind.JSONPATH, report.expr.kind)
    }

    @Test
    fun `前缀大小写不敏感`() {
        val report = SelectorReducer.reduce("@CSS:.a")
        assertEquals(SelectorKind.CSS, report.expr.kind)
    }

    @Test
    fun `未知前缀兜底纯文本`() {
        val report = SelectorReducer.reduce("@xpath2://div")
        assertEquals(SelectorKind.LITERAL, report.expr.kind)
        assertEquals(SelectorCause.UNKNOWN_PREFIX, report.expr.cause)
        assertEquals("@xpath2://div", report.expr.body)
    }

    @Test
    fun `缺冒号分隔兜底`() {
        val report = SelectorReducer.reduce("@cssabc")
        assertEquals(SelectorKind.LITERAL, report.expr.kind)
        assertEquals(SelectorCause.UNKNOWN_PREFIX, report.expr.cause)
    }

    @Test
    fun `空主体兜底 EMPTY_BODY`() {
        val report = SelectorReducer.reduce("@css:  ")
        assertEquals(SelectorKind.LITERAL, report.expr.kind)
        assertEquals(SelectorCause.EMPTY_BODY, report.expr.cause)
    }

    @Test
    fun `无前缀按纯文本`() {
        val report = SelectorReducer.reduce(".list li")
        assertEquals(SelectorKind.LITERAL, report.expr.kind)
        assertEquals(SelectorCause.LITERAL_FALLBACK, report.expr.cause)
        assertEquals(".list li", report.expr.body)
    }

    @Test
    fun `主体去首尾空白`() {
        val report = SelectorReducer.reduce("@css:  .a  ")
        assertEquals(".a", report.expr.body)
    }

    @Test
    fun `正常识别无留痕`() {
        val report = SelectorReducer.reduce("@css:a")
        assertTrue(report.traces.isEmpty())
    }

    @Test
    fun `降级事件写入留痕`() {
        val report = SelectorReducer.reduce("@bogus:zzz")
        assertEquals(1, report.traces.size)
        assertEquals(SelectorCause.UNKNOWN_PREFIX, report.traces[0].cause)
    }
}
