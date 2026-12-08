package io.legado.app.core.host.doutext

/**
 * 句子切片：start/end 为原文偏移（end 不含），text 为原句文本，terminator 为句末标点。
 * 为什么记偏移而不是只留文本：朗读高亮、批注定位、搜索回跳都要能回到原文位置。
 */
data class DoutextSentence(
    val start: Int,
    val end: Int,
    val text: String,
    val terminator: Char
)

/**
 * 断句结果四态，禁 null。
 * Ready 给出句列表与统计；Degraded 句子数超上限被截；
 * Empty 没有可断的内容；Failed 入参非法。
 */
sealed class DoutextResult {
    data class Ready(
        val sentences: List<DoutextSentence>,
        val charCount: Int,
        val longestIndex: Int
    ) : DoutextResult()

    data class Degraded(
        val sentences: List<DoutextSentence>,
        val dropped: Int
    ) : DoutextResult()

    data class Empty(
        val reasonKey: String
    ) : DoutextResult()

    data class Failed(
        val code: Int,
        val reasonKey: String
    ) : DoutextResult()
}

/** 句末标点集合，古文与现代中文合流，不区分全角半角以外的写法。 */
object DoutextTerminators {
    const val PERIOD = '。'
    const val QUESTION = '？'
    const val EXCLAIM = '！'
    const val SEMI = '；'
    const val COLON = '：'

    fun isTerminator(c: Char): Boolean =
        c == PERIOD || c == QUESTION || c == EXCLAIM || c == SEMI || c == COLON
}
