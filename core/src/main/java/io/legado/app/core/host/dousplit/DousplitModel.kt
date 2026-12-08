package io.legado.app.core.host.dousplit

/**
 * 长句再切分输入：sentence 为一句，limit 为每段最大字数。
 * 为什么单独一层：古文一句动辄数十字，整句朗读会把用户困在一个长音频里，必须再切。
 */
data class DousplitInput(
    val sentence: String,
    val limit: Int
)

/** 切出的片段：起止偏移相对原句，文本已 trim。 */
data class DousplitSegment(
    val start: Int,
    val end: Int,
    val text: String
)

/**
 * 再切分结果四态，禁 null。
 * Ready 给出片段表与最长段；Degraded 无法按标点切、只能按字数硬切；
 * Empty 没有可切内容；Failed 上限非法。
 */
sealed class DousplitResult {
    data class Ready(
        val segments: List<DousplitSegment>,
        val longestIndex: Int,
        val commaCount: Int
    ) : DousplitResult()

    data class Degraded(
        val segments: List<DousplitSegment>,
        val reasonKey: String
    ) : DousplitResult()

    data class Empty(
        val reasonKey: String
    ) : DousplitResult()

    data class Failed(
        val code: Int,
        val reasonKey: String
    ) : DousplitResult()
}

/** 次级停顿标点：逗号、顿号、分号、冒号，用作优先切点。 */
object DousplitPauses {
    fun isPause(c: Char): Boolean =
        c == '，' || c == '、' || c == '；' || c == '：' || c == ',' || c == ';'
}
