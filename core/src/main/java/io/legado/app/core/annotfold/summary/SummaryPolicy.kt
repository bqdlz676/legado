package io.legado.app.core.annotfold.summary

/**
 * 折叠摘要提炼口径策略（不可变纯数据）。
 *
 * 为什么独立成件：摘要字数上限、省略号形态、句读标点集合属可配置规则，集中此处定义，
 * 避免提炼分支里散落魔法数；同一策略贯穿回落、截断全流程，口径一致可复核。
 *
 * @param maxChars 摘要正文字数上限；超限按此截断并补省略号；<1 时提炼内核回落缺省上限
 * @param ellipsis 截断尾缀；默认单字符省略号，避免截断后读者误判为完整句
 * @param sentenceDelimiters 首句切分标点；命中首个标点即截到该标点（含），无标点则取整段
 */
data class SummaryPolicy(
    val maxChars: Int,
    val ellipsis: String,
    val sentenceDelimiters: Set<Char>,
) {
    companion object {
        /** 缺省摘要字数上限：60 字，够一句批注预览又不顶破徽标面板。 */
        const val DEFAULT_MAX_CHARS: Int = 60

        /** 缺省截断尾缀。 */
        const val DEFAULT_ELLIPSIS: String = "…"

        /** 缺省句读标点：中英文句末、分号与换行；问号叹号一并纳入，首句边界不漏切。 */
        val DEFAULT_DELIMITERS: Set<Char> = setOf('。', '！', '？', '!', '?', '；', ';', '\n')

        /** 缺省策略工厂：调用方无需逐个填默认值。 */
        fun defaultPolicy(): SummaryPolicy =
            SummaryPolicy(
                maxChars = DEFAULT_MAX_CHARS,
                ellipsis = DEFAULT_ELLIPSIS,
                sentenceDelimiters = DEFAULT_DELIMITERS,
            )
    }
}
