package io.legado.app.core.importsdeepen.meta

/**
 * 元数据抽取留痕枚举：命中 / 兜底 / 先出现 / 空值各记一笔。
 *
 * 为什么枚举化：留痕项是封闭集合，上层 when 可穷尽；用裸字符串会让拼写错误在运行时才暴露。
 */
enum class MetaNote {
    /** 书名命中标签且取值非空。 */
    TITLE_FOUND,

    /** 书名未抓到，已兜底为「未知」。 */
    TITLE_FALLBACK_UNKNOWN,

    /** 书名出现多个候选，按先出现保留第一个。 */
    TITLE_PICKED_FIRST,

    /** 作者命中标签且取值非空。 */
    AUTHOR_FOUND,

    /** 作者未抓到，已兜底为「未知」。 */
    AUTHOR_FALLBACK_UNKNOWN,

    /** 作者出现多个候选，按先出现保留第一个。 */
    AUTHOR_PICKED_FIRST,

    /** 简介命中标签且取值非空。 */
    INTRO_FOUND,

    /** 简介未抓到，已兜底为「未知」。 */
    INTRO_FALLBACK_UNKNOWN,

    /** 简介出现多个候选，按先出现保留第一个。 */
    INTRO_PICKED_FIRST,

    /** 标签命中但取值为空，按未命中处理并留痕。 */
    LABEL_BLANK_VALUE,

    /** 扫描过文本头部行段。 */
    HEAD_SCANNED,

    /** 扫描过文本尾部行段。 */
    TAIL_SCANNED,
}
