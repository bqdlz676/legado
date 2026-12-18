package io.legado.app.core.security.webview

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * SEC-WEBVIEW-01 转义渲染单测（纯 JVM，JUnit4；执行留云端 CI）。
 *
 * 锁定口径：外部文本先转义再插值；注入 `<script>` 不形成可执行节点；五个敏感字符全转义；
 * null / 畸形输入不崩；CSP 元信息非空。
 */
class HtmlEscapeRendererTest {

    /** 注入 `<script>alert(1)</script>` 经转义后不含裸 `<script`，且含实体转义形态。 */
    @Test
    fun `script injection neutralized by escaping`() {
        val out = HtmlEscapeRenderer.escape("<script>alert(1)</script>")
        assertFalse(HtmlEscapeRenderer.containsUnescapedScriptTag(out))
        assertTrue(out.contains("&lt;script"))
        assertTrue(out.contains("&lt;/script&gt;"))
    }

    /** 五个 HTML 敏感字符全部被转义为实体。 */
    @Test
    fun `all five sensitive chars escaped`() {
        val out = HtmlEscapeRenderer.escape("&<>\"'")
        assertTrue(out.contains("&amp;"))
        assertTrue(out.contains("&lt;"))
        assertTrue(out.contains("&gt;"))
        assertTrue(out.contains("&quot;"))
        assertTrue(out.contains("&#39;"))
    }

    /** 安全模板：不可信值先转义再插值，注入脚本不形成标记位。 */
    @Test
    fun `safe template escapes untrusted value before substitution`() {
        val template = SafeTemplate("<h1>{{title}}</h1><p>{{body}}</p>")
        val out = template.render(mapOf("title" to "<script>x</script>", "body" to "a & b"))
        assertFalse(HtmlEscapeRenderer.containsUnescapedScriptTag(out))
        assertTrue(out.contains("&lt;script&gt;x&lt;/script&gt;"))
        assertTrue(out.contains("a &amp; b"))
    }

    /** 取值为 null 的占位符按空串插入，不抛异常。 */
    @Test
    fun `null value inserted as empty without throwing`() {
        val out = SafeTemplate("<span>{{name}}</span>").render(mapOf("name" to null))
        assertEquals("<span></span>", out)
    }

    /** 模板 / 取值映射为 null：不抛异常，分别回落空串与原模板。 */
    @Test
    fun `null inputs handled without throwing`() {
        assertEquals("", HtmlEscapeRenderer.render(null, null))
        assertEquals("<div>{{x}}</div>", HtmlEscapeRenderer.render("<div>{{x}}</div>", null))
    }

    /** 未命中的占位符保留原样，由模板层兜底展示。 */
    @Test
    fun `unmatched placeholder kept as-is`() {
        val out = SafeTemplate("<div>{{x}}</div>").render(emptyMap())
        assertEquals("<div>{{x}}</div>", out)
    }

    /** CSP 元信息非空，且声明 script-src 'none'。 */
    @Test
    fun `csp meta disallows script execution`() {
        assertTrue(HtmlEscapeRenderer.CSP_META.isNotEmpty())
        assertTrue(HtmlEscapeRenderer.CSP_META.contains("script-src 'none'"))
    }
}
