package io.legado.app.core.a2.expr2

/**
 * 词法切分辅助件：把表达式源串切成记号序列。
 *
 * 纯扫描，不做优先级与结合性判定；数字允许整数与单小数点小数；无法识别的字符
 * 落 [TokenKind2.BAD]，交由求值内核判非法并回传位置下标。
 */
object Tokenizer2 {

    /**
     * 切分源串。
     * @param source 表达式原文
     * @return 记号列表，末尾补 [TokenKind2.END]
     */
    fun tokenize(source: String): List<Token2> {
        val tokens = mutableListOf<Token2>()
        var i = 0
        while (i < source.length) {
            val c = source[i]
            if (c == ' ' || c == '\t' || c == '\n' || c == '\r') {
                i++
                continue
            }
            when {
                c.isDigit() || c == '.' -> {
                    val start = i
                    var dotSeen = false
                    var expSeen = false
                    while (i < source.length) {
                        val ch = source[i]
                        when {
                            ch.isDigit() -> i++
                            ch == '.' && !dotSeen && !expSeen -> { dotSeen = true; i++ }
                            (ch == 'e' || ch == 'E') && !expSeen -> {
                                expSeen = true
                                i++
                                if (i < source.length && (source[i] == '+' || source[i] == '-')) i++
                            }
                            else -> break
                        }
                    }
                    tokens.add(Token2(TokenKind2.NUMBER, source.substring(start, i), start))
                }
                c == '+' -> { tokens.add(Token2(TokenKind2.PLUS, "+", i)); i++ }
                c == '-' -> { tokens.add(Token2(TokenKind2.MINUS, "-", i)); i++ }
                c == '*' -> { tokens.add(Token2(TokenKind2.STAR, "*", i)); i++ }
                c == '/' -> { tokens.add(Token2(TokenKind2.SLASH, "/", i)); i++ }
                c == '(' -> { tokens.add(Token2(TokenKind2.LPAREN, "(", i)); i++ }
                c == ')' -> { tokens.add(Token2(TokenKind2.RPAREN, ")", i)); i++ }
                else -> {
                    tokens.add(Token2(TokenKind2.BAD, c.toString(), i))
                    i++
                }
            }
        }
        tokens.add(Token2(TokenKind2.END, "", -1))
        return tokens
    }
}
