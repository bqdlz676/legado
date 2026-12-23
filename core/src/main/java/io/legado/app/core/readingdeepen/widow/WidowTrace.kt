package io.legado.app.core.readingdeepen.widow

/**
 * 孤行控制留痕封闭族：末行一字是否回溯挤压、挤压成败都落明确结论。
 *
 * 为什么成败分开留痕：挤压成功是排版改动，失败保留原样是兜底；界面回查时要能区分
 * 「动过」与「没动」，混记一条会让上层误以为孤行已消除。
 */
sealed interface WidowTrace {

    /** 末行多字，不存在孤行；[lastLineChars] 为末行实际字数。 */
    data class NoWidow(val lastLineChars: Int) : WidowTrace

    /** 末行一字已回溯挤入前一行；[char] 为被移动的字，[prevLineIndex] 为前一行行号。 */
    data class SqueezedBack(val char: Char, val prevLineIndex: Int, val movedFromLine: Int) : WidowTrace

    /** 回溯失败保留原样；[reason] 说明失败原因（前一行已满 / 无前一行）。 */
    data class KeepOriginalFailed(val char: Char, val reason: String) : WidowTrace

    /** 入参非法（空行表 / 行文字为空串）；不出挤压结果。 */
    data class InvalidInput(val reason: String) : WidowTrace
}
