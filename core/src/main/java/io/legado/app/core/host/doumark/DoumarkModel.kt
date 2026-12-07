package io.legado.app.core.host.doumark

/**
 * 句读标注输入：text 为无标点原文，marks 为插入位置（在第 marks[i] 个字符之后插入标记）。
 * 为什么用位置列表而不是直接改文本：用户可能反复增删标注，位置列表能撤销，改文本不能。
 */
data class DoumarkInput(
    val text: String,
    val marks: List<Int>
)

/** 一处标注：pos 为原文位置，mark 为标点字符。 */
data class DoumarkPoint(
    val pos: Int,
    val mark: Char
)

/**
 * 标注结果四态，禁 null。
 * Ready 给出成品文本与标注点；Degraded 位置越界被丢弃；
 * Empty 无标注；Failed 原文为空。
 */
sealed class DoumarkResult {
    data class Ready(
        val markedText: String,
        val points: List<DoumarkPoint>,
        val inserted: Int
    ) : DoumarkResult()

    data class Degraded(
        val markedText: String,
        val points: List<DoumarkPoint>,
        val dropped: Int
    ) : DoumarkResult()

    data class Empty(
        val reasonKey: String
    ) : DoumarkResult()

    data class Failed(
        val code: Int,
        val reasonKey: String
    ) : DoumarkResult()
}
