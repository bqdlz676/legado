package io.legado.app.core.textmetrics.fit

import kotlin.math.ceil

/** 行数估算：按每行字符宽度推算需要几行。 */
object LineEstimator {

    /**
     * 估算 chars 个字符需要的行数。
     * @param breakAtWidth=false：按字符宽度向上取整，一行装不满也占一行。
     * @param breakAtWidth=true：只计完整行，不足一行的余量不计入整行数。
     */
    fun lines(chars: Int, charsPerLine: Int, breakAtWidth: Boolean): Int {
        val width = if (charsPerLine <= 0) 1 else charsPerLine // 行宽非法时兜底为 1，避免除零与无限大行数
        val safeChars = if (chars < 0) 0 else chars // 负字符数按 0 处理，防止估算出负行数
        if (safeChars == 0) return 0
        return if (breakAtWidth) {
            safeChars / width // 整行数：向下取整，余量留给 overflow
        } else {
            ceil(safeChars.toDouble() / width).toInt() // 向上取整：半行也占一整行
        }
    }
}
