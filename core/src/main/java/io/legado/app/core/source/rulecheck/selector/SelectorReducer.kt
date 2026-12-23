package io.legado.app.core.source.rulecheck.selector

/**
 * 归约留痕一条；原因与原始片段并列，供上层摘要展示降级来源。
 * @param cause 兜底/降级原因
 * @param raw 触发留痕的原始规则串
 * @param note 人类可读说明，仅用于摘要展示
 */
data class SelectorTrace(
    val cause: SelectorCause,
    val raw: String,
    val note: String,
)

/**
 * 归约报告：expr 为终态口径，traces 记录兜底/降级事件；正常识别时 traces 为空表。
 */
data class SelectorReport(
    val expr: SelectorExpr,
    val traces: List<SelectorTrace>,
)

/**
 * 选择器前缀归约器（纯 JVM 纯函数）。
 *
 * 识别表：@css / @xpath / @regex / @jsonpath / @json(别名)。前缀大小写不敏感，
 * 前缀与主体以首个 `:` 分隔。未识别、缺分隔符或主体空白一律兜底 LITERAL 并记原因，
 * 全程不抛异常。
 *
 * 〔纯函数承诺〕不修改入参，不读时钟、不打日志、不调随机数。
 */
object SelectorReducer {

    /** 前缀小写 → 口径枚举；@json 作为 @jsonpath 的历史别名同归 JSONPATH。 */
    private val PREFIX_KIND: Map<String, SelectorKind> = mapOf(
        "@css" to SelectorKind.CSS,
        "@xpath" to SelectorKind.XPATH,
        "@regex" to SelectorKind.REGEX,
        "@jsonpath" to SelectorKind.JSONPATH,
        "@json" to SelectorKind.JSONPATH,
    )

    /** 归约单条规则串；空白原文归为空主体纯文本。 */
    fun reduce(raw: String): SelectorReport {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("@")) {
            // 无前缀：纯文本兜底，属常规口径而非错误。
            val expr = SelectorExpr(SelectorKind.LITERAL, trimmed, SelectorCause.LITERAL_FALLBACK)
            return SelectorReport(
                expr,
                listOf(SelectorTrace(SelectorCause.LITERAL_FALLBACK, raw, "无前缀，按纯文本处理")),
            )
        }

        val colon = trimmed.indexOf(':')
        if (colon < 0) {
            // 有 @ 无分隔符：形似前缀但拆不出主体，整体降级，避免把整串误当选择器。
            val expr = SelectorExpr(SelectorKind.LITERAL, trimmed, SelectorCause.UNKNOWN_PREFIX)
            return SelectorReport(
                expr,
                listOf(SelectorTrace(SelectorCause.UNKNOWN_PREFIX, raw, "前缀缺少冒号分隔")),
            )
        }

        val prefix = trimmed.substring(0, colon).lowercase()
        val body = trimmed.substring(colon + 1).trim()
        val kind = PREFIX_KIND[prefix]
        if (kind == null) {
            val expr = SelectorExpr(SelectorKind.LITERAL, trimmed, SelectorCause.UNKNOWN_PREFIX)
            return SelectorReport(
                expr,
                listOf(SelectorTrace(SelectorCause.UNKNOWN_PREFIX, raw, "未识别前缀 $prefix")),
            )
        }
        if (body.isEmpty()) {
            val expr = SelectorExpr(SelectorKind.LITERAL, trimmed, SelectorCause.EMPTY_BODY)
            return SelectorReport(
                expr,
                listOf(SelectorTrace(SelectorCause.EMPTY_BODY, raw, "前缀 $prefix 主体为空")),
            )
        }
        val expr = SelectorExpr(kind, body, SelectorCause.OK)
        return SelectorReport(expr, emptyList())
    }
}
