package io.legado.app.core.statweek.weekletter

/**
 * 拼装完成的周报一行（不可变输出单元）。
 *
 * 为什么合并计数与来源标签都保留：前端要区分「一行本来就是一项」与「多项同值并到一行」；
 * 只给整句文本就无法回查这行由哪几条草稿合并而来。
 *
 * @param text 拼装并按行宽截断后的整句文本
 * @param mergedCount 并入本行的草稿条数；未合并时为 1
 * @param sourceLabels 并入本行的标签，按首次出现顺序排列，重复标签已去重
 */
data class LetterLine(
    val text: String,
    val mergedCount: Int,
    val sourceLabels: List<String>,
)
