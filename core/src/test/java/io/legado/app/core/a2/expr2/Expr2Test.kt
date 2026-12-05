package io.legado.app.core.a2.expr2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * expr2 三件（ExprEvaluator2 / Tokenizer2 / ExprStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：乘除优先于加减；同级左结合；括号改优先级；一元正负号
 * 记推定；未闭合括号推定收口；除零 / 非法字符 / 空表达式判非法并回传错误下标；
 * 越界钳到有限边界；统计分项对账。
 */
class Expr2Test {

    /** 正常：1 + 2 = 3。 */
    @Test
    fun addPlain() {
        val result = ExprEvaluator2.evaluate("1+2")
        assertEquals(3.0, result.value, 1e-9)
        assertEquals(ExprMark2.PLAIN, result.mark)
        assertEquals(-1, result.errorIndex)
    }

    /** 正常：乘除优先于加减，2 + 3×4 = 14。 */
    @Test
    fun precedenceMulBeforeAdd() {
        val result = ExprEvaluator2.evaluate("2+3*4")
        assertEquals(14.0, result.value, 1e-9)
        assertEquals(ExprMark2.PLAIN, result.mark)
    }

    /** 正常：括号改写优先级，(2+3)×4 = 20。 */
    @Test
    fun parenthesesOverride() {
        val result = ExprEvaluator2.evaluate("(2+3)*4")
        assertEquals(20.0, result.value, 1e-9)
        assertEquals(ExprMark2.PLAIN, result.mark)
    }

    /** 边界：减法左结合，10 - 3 - 2 = 5。 */
    @Test
    fun leftAssociativeSub() {
        val result = ExprEvaluator2.evaluate("10-3-2")
        assertEquals(5.0, result.value, 1e-9)
        assertEquals(ExprMark2.PLAIN, result.mark)
    }

    /** 正常：8 / 4 = 2。 */
    @Test
    fun divisionPlain() {
        val result = ExprEvaluator2.evaluate("8/4")
        assertEquals(2.0, result.value, 1e-9)
        assertEquals(ExprMark2.PLAIN, result.mark)
    }

    /** 正常：小数参与四则，1.5 + 2.5 = 4.0。 */
    @Test
    fun decimalNumber() {
        val result = ExprEvaluator2.evaluate("1.5+2.5")
        assertEquals(4.0, result.value, 1e-9)
        assertEquals(ExprMark2.PLAIN, result.mark)
    }

    /** 推定：开头一元负号，-3 + 5 = 2，记 ASSUMED。 */
    @Test
    fun unaryMinusAssumed() {
        val result = ExprEvaluator2.evaluate("-3+5")
        assertEquals(2.0, result.value, 1e-9)
        assertEquals(ExprMark2.ASSUMED, result.mark)
    }

    /** 推定：开头一元正号，+3×2 = 6，记 ASSUMED。 */
    @Test
    fun unaryPlusAssumed() {
        val result = ExprEvaluator2.evaluate("+3*2")
        assertEquals(6.0, result.value, 1e-9)
        assertEquals(ExprMark2.ASSUMED, result.mark)
    }

    /** 边界：末尾缺右括号按推定闭合，(1+2 得 3，记 ASSUMED。 */
    @Test
    fun trailingParenAssumed() {
        val result = ExprEvaluator2.evaluate("(1+2")
        assertEquals(3.0, result.value, 1e-9)
        assertEquals(ExprMark2.ASSUMED, result.mark)
    }

    /** 边界：空白字符被跳过，不影响求值。 */
    @Test
    fun whitespaceIgnored() {
        val result = ExprEvaluator2.evaluate(" 1 + 2 ")
        assertEquals(3.0, result.value, 1e-9)
        assertEquals(ExprMark2.PLAIN, result.mark)
    }

    /** 非法：5 / 0 判除零，错误下标为除号位置 1。 */
    @Test
    fun divisionByZeroInvalid() {
        val result = ExprEvaluator2.evaluate("5/0")
        assertEquals(0.0, result.value, 1e-9)
        assertEquals(ExprMark2.INVALID, result.mark)
        assertEquals(1, result.errorIndex)
    }

    /** 非法：表达式内出现字母 a，BAD 记号位于下标 2。 */
    @Test
    fun illegalCharInvalid() {
        val result = ExprEvaluator2.evaluate("1+a")
        assertEquals(ExprMark2.INVALID, result.mark)
        assertEquals(2, result.errorIndex)
    }

    /** 非法：空表达式直接判 INVALID，错误下标 -1。 */
    @Test
    fun emptyInvalid() {
        val result = ExprEvaluator2.evaluate("   ")
        assertEquals(ExprMark2.INVALID, result.mark)
        assertEquals(-1, result.errorIndex)
    }

    /** 钳制：1e308 × 10 溢出有限范围，钳到 +MAX_VALUE，记 CLAMPED。 */
    @Test
    fun overflowClamped() {
        val result = ExprEvaluator2.evaluate("1e308*10")
        assertEquals(Double.MAX_VALUE, result.value, 1e-9)
        assertEquals(ExprMark2.CLAMPED, result.mark)
        assertTrue(!result.value.isNaN() && !result.value.isInfinite())
    }

    /** 正常：累加器对账求值 / 三态分桶与除零 / 溢出 / 括号错配计数；Empty 基线全零。 */
    @Test
    fun recorderSnapshotCountersAndEmptyBaseline() {
        val recorder = ExprStats2Recorder()
        recorder.recordResult(ExprMark2.PLAIN, divZero = false, overflow = false, parenMismatch = false)
        recorder.recordResult(ExprMark2.ASSUMED, divZero = false, overflow = false, parenMismatch = true)
        recorder.recordResult(ExprMark2.INVALID, divZero = true, overflow = false, parenMismatch = false)
        recorder.recordResult(ExprMark2.CLAMPED, divZero = false, overflow = true, parenMismatch = false)
        val stats = recorder.snapshot()
        assertEquals(4, stats.evaluatedCount)
        assertEquals(1, stats.plainCount)
        assertEquals(1, stats.assumedCount)
        assertEquals(1, stats.clampedCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(1, stats.divZeroCount)
        assertEquals(1, stats.overflowCount)
        assertEquals(1, stats.parenMismatchCount)
        assertEquals(ExprStats2.Empty, ExprStats2.snapshot(0, 0, 0, 0, 0, 0, 0, 0))
    }
}
