package io.legado.app.core.source.rulecheck.selector

/**
 * 归约后的选择器表达式：口径枚举 + 主体串 + 原因。
 *
 * @param kind 归一后的口径
 * @param body 归一后的主体串（已去首尾空白）；LITERAL 时为原文整体
 * @param cause 归约原因，见 [SelectorCause]
 */
data class SelectorExpr(
    val kind: SelectorKind,
    val body: String,
    val cause: SelectorCause,
) {
    /** 是否兜底为纯文本口径；上层据此决定是否走解析器分支。 */
    val isLiteral: Boolean get() = kind == SelectorKind.LITERAL
}
