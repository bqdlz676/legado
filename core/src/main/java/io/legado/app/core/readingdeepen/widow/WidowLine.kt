package io.legado.app.core.readingdeepen.widow

/**
 * 段落内一行：段内行号 + 文字快照；不可变。
 *
 * 为什么行号随行走：孤行裁决要回贴到具体行，回执按行号回查比按内容比对稳——
 * 两行文字相同也能区分先后。
 */
data class WidowLine(
    val index: Int,
    val text: String,
) {
    /** 本行字数；孤行判定只认字数，不认字宽。 */
    val charCount: Int get() = text.length
}
