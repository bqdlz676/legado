package io.legado.app.core.a2.expr2

/**
 * 表达式求值三态标记（包内自声明，不跨包引用）。
 *
 * - [PLAIN] 正常：四则、括号、优先级结合性均按标准口径求值。
 * - [ASSUMED] 推定：出现一元正负号，或末尾未闭合括号按推定收口。
 * - [CLAMPED] 钳制：运算结果超出有限取值范围，钳到 ±[Double.MAX_VALUE]。
 * - [INVALID] 非法：除零、非数结果、非法字符、括号错配、空表达式。
 */
enum class ExprMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 词法记号体例。
 */
enum class TokenKind2 { NUMBER, PLUS, MINUS, STAR, SLASH, LPAREN, RPAREN, BAD, END }

/**
 * 词法记号。
 *
 * @param kind 记号体例
 * @param text 原文片段
 * @param index 记号在源串中的起始下标；END 为 -1
 */
data class Token2(
    val kind: TokenKind2,
    val text: String,
    val index: Int,
)

/**
 * 求值回执。
 *
 * @param value 求值结果；非法时回 0.0
 * @param mark 三态标记
 * @param errorIndex 首个错误位置在源串中的下标；无错误为 -1
 * @param note 判定说明
 */
data class EvalResult2(
    val value: Double,
    val mark: ExprMark2,
    val errorIndex: Int,
    val note: String,
    val parenMismatch: Boolean = false,
)
