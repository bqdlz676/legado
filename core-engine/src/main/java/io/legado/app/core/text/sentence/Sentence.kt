package io.legado.app.core.text.sentence

/**
 * 一句切分结果：偏移相对传入片段——调用方把哪一段正文传给切分器，[start] / [end]
 * 就从哪一段的 0 起算，不跨段、不补章内前缀。
 *
 * 〔区间口径〕半开区间 `[start, end)`：[start] 含、[end] 不含；[text] 恒等于
 * `source.substring(start, end)`，**尾断句标点不计入本句**。标点字符落在 `end`：
 * 连续断句标点串占据 `[end, 下一句 start)`；末句无标点时 `end = source.length`。
 * 单测按此口径回源断言：`source.substring(start, end) == text`，且有标点首句的
 * `source[end]` 即为其尾标点。
 *
 * 为什么尾标点不入句：上层句级锚点（典故 / 注疏 / 人物出场）的 charOffset 只应落在
 * 正文内；标点位置交给 [SentenceWindow] 按近似回退，避免锚点悬在标点上把句界带偏。
 *
 * [index] 为本句在片段内的序号，0 起；极短句合并后按合并后顺序重排。
 */
data class Sentence(
    val text: String,
    val start: Int,
    val end: Int,
    val index: Int,
) {

    /** 句长（正文字符数，不含尾标点）；与 [text].length 同值，供统计口径直接取用。 */
    val length: Int get() = end - start
}
