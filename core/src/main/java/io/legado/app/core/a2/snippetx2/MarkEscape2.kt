package io.legado.app.core.a2.snippetx2

/**
 * 标记转义辅助件：把正文里出现的标记字面量（开签 / 闭签）加转义前缀，
 * 避免被成品串误判为标签边界。
 *
 * 纯 `indexOf` 循环扫描，无正则、无三方库；返回转义后串与转义处数。
 */
object MarkEscape2 {

    /** 默认转义前缀字符。 */
    const val DEFAULT_ESCAPE: Char = '\\'

    /**
     * 转义正文中出现的 [literal] 字面量。
     *
     * @param text 待转义原文
     * @param literal 需要规避的标记字面量（开签或闭签）
     * @param esc 转义前缀字符
     * @return 转义后串与命中处数；字面量为空时原样返回、计数 0
     */
    fun escapeLiteral(text: String, literal: String, esc: Char = DEFAULT_ESCAPE): Pair<String, Int> {
        if (literal.isEmpty()) return text to 0
        val sb = StringBuilder()
        var i = 0
        var count = 0
        while (i < text.length) {
            val idx = text.indexOf(literal, i)
            if (idx < 0) {
                sb.append(text.substring(i))
                break
            }
            sb.append(text.substring(i, idx))
            sb.append(esc).append(literal)
            count++
            i = idx + literal.length
        }
        return sb.toString() to count
    }
}
