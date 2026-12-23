package io.legado.app.core.source.rulecheck.selector

/** 归约原因：OK 为正常识别；其余四类为兜底或降级口径，便于上层区分错误与常规纯文本。 */
enum class SelectorCause {
    /** 前缀被识别，主体非空。 */
    OK,

    /** 形似前缀（@ 开头）但未在识别表内，整体降级纯文本。 */
    UNKNOWN_PREFIX,

    /** 前缀已识别，但主体串空白，降级纯文本。 */
    EMPTY_BODY,

    /** 原文无前缀，按纯文本处理。 */
    LITERAL_FALLBACK,
}
