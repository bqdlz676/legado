package io.legado.app.core.a2.expr2

import kotlin.math.isFinite

/**
 * 表达式求值内核（核心件）。
 *
 * 文法：expr = term (('+' | '-') term)*；term = factor (('*' | '/') factor)*；
 * factor = NUMBER | '(' expr ')' | '-' factor | '+' factor。
 * 优先级乘除高于加减，同级左结合；除零与非数判 INVALID，越界有限性失败钳到
 * ±[Double.MAX_VALUE] 记 CLAMPED；一元正负号与未闭合括号记 ASSUMED。
 */
object ExprEvaluator2 {

    /**
     * 求值入口。
     * @param source 表达式原文
     * @return 求值回执；非法时 value 回 0.0、errorIndex 给出首个错误下标
     */
    fun evaluate(source: String): EvalResult2 {
        if (source.isBlank()) {
            return EvalResult2(0.0, ExprMark2.INVALID, -1, "表达式为空")
        }
        val engine = Engine(source)
        return engine.run()
    }

    /** 递归下降引擎，单次求值私有实例，不跨调用共享状态。 */
    private class Engine(source: String) {

        private val tokens = Tokenizer2.tokenize(source)
        private var pos = 0
        private var failure: EvalResult2? = null
        private var assumed = false
        private var overflow = false
        private var parenMismatch = 0

        private fun peek(): Token2 = tokens[pos]

        private fun advance(): Token2 = tokens[pos++]

        fun run(): EvalResult2 {
            val value = parseExpr()
            if (peek().kind == TokenKind2.RPAREN) {
                fail(peek().index, "多余的右括号")
            }
            failure?.let { return it }
            val mark = when {
                overflow -> ExprMark2.CLAMPED
                assumed -> ExprMark2.ASSUMED
                else -> ExprMark2.PLAIN
            }
            val note = when (mark) {
                ExprMark2.PLAIN -> "正常四则求值"
                ExprMark2.ASSUMED -> "一元符号或未闭合括号按推定收口"
                ExprMark2.CLAMPED -> "结果越界，钳到有限取值边界"
                ExprMark2.INVALID -> "求值失败"
            }
            return EvalResult2(value, mark, -1, note, parenMismatch = parenMismatch > 0)
        }

        private fun parseExpr(): Double {
            var left = parseTerm()
            while (peek().kind == TokenKind2.PLUS || peek().kind == TokenKind2.MINUS) {
                val op = advance()
                val right = parseTerm()
                left = if (op.kind == TokenKind2.PLUS) left + right else left - right
                left = clampIfNeeded(left)
            }
            return left
        }

        private fun parseTerm(): Double {
            var left = parseFactor()
            while (peek().kind == TokenKind2.STAR || peek().kind == TokenKind2.SLASH) {
                val op = advance()
                val right = parseFactor()
                if (op.kind == TokenKind2.SLASH) {
                    if (right == 0.0) {
                        fail(op.index, "除数为零")
                        return 0.0
                    }
                    left = left / right
                } else {
                    left = left * right
                }
                left = clampIfNeeded(left)
            }
            return left
        }

        private fun parseFactor(): Double {
            return when (peek().kind) {
                TokenKind2.MINUS -> {
                    advance()
                    assumed = true
                    -parseFactor()
                }
                TokenKind2.PLUS -> {
                    advance()
                    assumed = true
                    parseFactor()
                }
                TokenKind2.LPAREN -> {
                    advance()
                    val inner = parseExpr()
                    if (peek().kind == TokenKind2.RPAREN) {
                        advance()
                    } else {
                        parenMismatch++
                        assumed = true
                    }
                    inner
                }
                TokenKind2.NUMBER -> {
                    val token = advance()
                    token.text.toDoubleOrNull() ?: run {
                        fail(token.index, "数字字面量无法解析")
                        0.0
                    }
                }
                TokenKind2.BAD -> {
                    val token = peek()
                    fail(token.index, "非法字符「${token.text}」")
                    0.0
                }
                else -> {
                    fail(peek().index, "表达式此处缺操作数")
                    0.0
                }
            }
        }

        /** 结果超出有限范围时钳到 ±MAX_VALUE，并记溢出。 */
        private fun clampIfNeeded(value: Double): Double {
            if (isFinite(value)) return value
            overflow = true
            return if (value < 0) -Double.MAX_VALUE else Double.MAX_VALUE
        }

        private fun fail(index: Int, note: String) {
            if (failure == null) {
                failure = EvalResult2(0.0, ExprMark2.INVALID, index, note)
            }
        }
    }
}
