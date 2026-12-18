package io.legado.app.core.security.webview

/**
 * SEC-WEBVIEW-01 转义渲染内核（落文3.0 总规格 v3 §4.3 / §6.6 NAV-WEBVIEW-01）。
 *
 * 职责：把外部不可信文本转义后再嵌入 HTML 模板，保证注入的 `<script>` 等标签落到文本节点，
 * 不被解析为可执行标记位。纯 JVM，不依赖 Android 运行时。
 *
 * 口径：
 * - 转义字符：`&` `<` `>` `"` `'`（先转义 `&`，避免二次转义）；
 * - 模板本身视为可信来源；占位符 `{{key}}` 的取值先转义再插值；
 * - null、空串、畸形输入一律不抛异常，按空串/原样兜底。
 */
object HtmlEscapeRenderer {

    /**
     * 注入页面的 Content Security Policy 元信息：禁脚本执行、仅放行自样式。
     * 与转义渲染叠加：即使有标签漏网，script-src 'none' 阻断脚本可达性。
     */
    const val CSP_META: String =
        "<meta http-equiv=\"Content-Security-Policy\" content=\"default-src 'self'; script-src 'none'; style-src 'self' 'unsafe-inline'\">"

    /**
     * HTML 文本转义：五个敏感字符转为实体。null 按空串处理，不抛异常。
     */
    fun escape(raw: String?): String {
        if (raw == null) return ""
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            when (ch) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                '\'' -> sb.append("&#39;")
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    /**
     * 安全模板渲染：占位符 `{{key}}` 替换为已转义的不可信值。
     *
     * 先转义后替换（转义发生在插值之前），保证注入值里的标签字符永远落到文本节点而非标记位；
     * 模板为 null 按空串处理；取值映射为 null 时原样返回模板；未命中的占位符保留原样。
     */
    fun render(template: String?, values: Map<String, String?>?): String {
        if (template == null) return ""
        if (values == null) return template
        var out = template
        for ((key, rawValue) in values) {
            if (key.isEmpty()) continue
            val safe = escape(rawValue)
            out = out.replace("{{$key}}", safe)
        }
        return out
    }

    /**
     * 判定输出 HTML 中是否仍存在未转义的可执行 `<script>` 起始标签。
     * 供接入层与测试兜底复核：转义后文本只应出现实体形态 `&lt;script`。
     */
    fun containsUnescapedScriptTag(html: String?): Boolean {
        if (html == null) return false
        // 转义后的 `<` 已是实体 `&lt;`，裸 `<script` 只可能来自未转义标签。
        return html.lowercase().contains("<script")
    }
}

/**
 * 安全模板绑定：把可信模板与取值映射隔离，插值前统一走 [HtmlEscapeRenderer.escape]。
 *
 * 用法：`SafeTemplate("<h1>{{title}}</h1>").render(mapOf("title" to untrusted))`。
 *
 * @param template 可信模板字符串，占位符形如 `{{key}}`。
 */
class SafeTemplate(val template: String) {

    /** 按已转义口径渲染模板；values 为 null 时原样返回模板。 */
    fun render(values: Map<String, String?>?): String =
        HtmlEscapeRenderer.render(template, values)

    /** 生成占位符字面量，便于模板与取值键对齐。 */
    fun placeholder(key: String): String = "{{$key}}"
}
