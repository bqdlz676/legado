package io.legado.app.core.source.rulecheck.selector

/** 选择器口径枚举；LITERAL 为无选择器语义的纯文本兜底。 */
enum class SelectorKind {
    /** CSS 选择器，前缀 @css。 */
    CSS,

    /** XPath 表达式，前缀 @xpath。 */
    XPATH,

    /** 正则表达式，前缀 @regex。 */
    REGEX,

    /** JSONPath 表达式，前缀 @jsonpath；@json 为兼容别名，同归此口径。 */
    JSONPATH,

    /** 纯文本：未识别前缀、空主体或无前缀时的兜底口径。 */
    LITERAL,
}
