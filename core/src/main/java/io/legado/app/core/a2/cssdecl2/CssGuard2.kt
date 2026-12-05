package io.legado.app.core.a2.cssdecl2

/** 注释剥离回执：清理后文本、完整注释条数、注释是否未闭合。 */
data class CommentStrip2(
    val text: String,
    val commentCount: Int,
    val unterminated: Boolean,
)

/** 分号切段回执：切段列表、受保护未切段的分号个数。 */
data class SplitDecl2(
    val segments: List<String>,
    val protectedSemicolonCount: Int,
)

/**
 * CSS 声明块辅助件：注释剥离与括号 / 引号保护切分。
 *
 * 为什么单列守卫：切分状态机要同时跟踪圆括号、方括号、花括号三层深度与两种引号，
 * 内核件只消费切段结果，状态细节收敛在本件，便于单测回源括号保护支路。
 *
 * 纯计算：无 IO、无线程、无正则，逐字符推进。
 */
object CssGuard2 {

    /**
     * 剥离 `/* ... */` 注释。未闭合注释截到块尾，剩余残段不再参与声明解析。
     */
    fun stripComments(input: String): CommentStrip2 {
        val out = StringBuilder()
        var i = 0
        var comments = 0
        var unterminated = false
        while (i < input.length) {
            if (i + 1 < input.length && input[i] == '/' && input[i + 1] == '*') {
                val end = indexOfCloseComment(input, i + 2)
                if (end < 0) {
                    unterminated = true
                    comments++
                    break
                }
                comments++
                i = end + 2
            } else {
                out.append(input[i])
                i++
            }
        }
        return CommentStrip2(out.toString(), comments, unterminated)
    }

    private fun indexOfCloseComment(input: String, from: Int): Int {
        var i = from
        while (i + 1 < input.length) {
            if (input[i] == '*' && input[i + 1] == '/') return i
            i++
        }
        return -1
    }

    /**
     * 按分号切段；括号 / 方括号 / 花括号内层与引号串内的分号原样保留在当前段内。
     */
    fun splitDeclarations(body: String): SplitDecl2 {
        val segments = mutableListOf<String>()
        val current = StringBuilder()
        var depthParen = 0
        var depthBracket = 0
        var depthBrace = 0
        var quote: Char? = null
        var protectedSemi = 0
        var i = 0
        while (i < body.length) {
            val ch = body[i]
            when {
                quote != null -> {
                    current.append(ch)
                    if (ch == quote) quote = null
                }
                ch == '"' || ch == '\'' -> {
                    quote = ch
                    current.append(ch)
                }
                ch == '(' -> { depthParen++; current.append(ch) }
                ch == ')' -> { if (depthParen > 0) depthParen--; current.append(ch) }
                ch == '[' -> { depthBracket++; current.append(ch) }
                ch == ']' -> { if (depthBracket > 0) depthBracket--; current.append(ch) }
                ch == '{' -> { depthBrace++; current.append(ch) }
                ch == '}' -> { if (depthBrace > 0) depthBrace--; current.append(ch) }
                ch == ';' && depthParen == 0 && depthBracket == 0 && depthBrace == 0 -> {
                    segments.add(current.toString())
                    current.clear()
                }
                ch == ';' -> {
                    protectedSemi++
                    current.append(ch)
                }
                else -> current.append(ch)
            }
            i++
        }
        segments.add(current.toString())
        return SplitDecl2(segments, protectedSemi)
    }
}
