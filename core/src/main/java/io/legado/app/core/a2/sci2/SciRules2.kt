package io.legado.app.core.a2.sci2

import kotlin.math.abs
import java.math.BigDecimal
import java.math.RoundingMode
/**
 * 科学计数法辅助件：有效位舍入、十进制归一、规范形拼串。
 *
 * 为什么规则表单独成件：核心件只做回执编排，有效位舍入与位值迁移
 * 收敛在本件；后续若要扩展新舍入档或新指数口径，只动本件字典与算式，不动回执口径。
 *
 * 纯内存算术：无 IO、无线程、无可变全局；入参出参均不可变。
 */
object SciRules2 {

    /** 有效位上限：Double 尾数约 15~16 位，取 15 为安全定标。 */
    const val MAX_SIGNIFICANT: Int = 15

    /** 指数段位数上限：超过即视为越界畸形，避免 toInt 溢出。 */
    const val EXP_DIGIT_LIMIT: Int = 4

    /**
     * 按有效位把 [bd] 舍入到 [sig] 位有效数字（HALF_UP，半值向上）。
     * 入参为零直接返零；sig 越界时按 [MAX_SIGNIFICANT] 收口。
     */
    fun roundSignificant(bd: BigDecimal, sig: Int): BigDecimal {
        if (bd.signum() == 0) return bd
        val safeSig = sig.coerceIn(1, MAX_SIGNIFICANT)
        var mag = bd.abs()
        var order = 0
        while (mag >= BigDecimal.TEN) {
            mag = mag.movePointLeft(1)
            order++
        }
        while (mag < BigDecimal.ONE) {
            mag = mag.movePointRight(1)
            order--
        }
        val scale = safeSig - 1 - order
        return bd.setScale(scale, RoundingMode.HALF_UP)
    }

    /**
     * 把 [bd] 归一到尾数 ∈ [1,10)（零例外），返回 (归一尾数, 十进制指数)。
     * [sig] 为 0 时不做有效位舍入；进位到 10 时指数补一、尾数退一位。
     */
    fun normalize(bd: BigDecimal, sig: Int = 0): Pair<BigDecimal, Int> {
        if (bd.signum() == 0) return BigDecimal.ZERO to 0
        var exp = 0
        var mant = bd.abs()
        while (mant >= BigDecimal.TEN) {
            mant = mant.movePointLeft(1)
            exp++
        }
        while (mant < BigDecimal.ONE) {
            mant = mant.movePointRight(1)
            exp--
        }
        if (sig > 0) {
            mant = mant.setScale((sig - 1).coerceAtLeast(0), RoundingMode.HALF_UP)
            if (mant >= BigDecimal.TEN) {
                mant = mant.movePointLeft(1)
                exp++
            }
        }
        return mant to exp
    }

    /**
     * 拼规范形 `[±]d.dddE±n`：尾数保留一位整数位，小数位去尾零但至少留一位；
     * 指数显式带正负号，负指数带 `-`，非负指数带 `+`。
     */
    fun canonicalText(mantissa: BigDecimal, exponent: Int, sign: Int): String {
        val signPrefix = if (sign < 0) "-" else ""
        val absMant = mantissa.abs()
        val plain = if (absMant.compareTo(BigDecimal.ZERO) == 0) {
            "0.0"
        } else {
            val stripped = absMant.stripTrailingZeros().toPlainString()
            if (stripped.contains('.')) stripped else "$stripped.0"
        }
        val expSign = if (exponent >= 0) "+" else "-"
        return "$signPrefix$plainE${expSign}${abs(exponent)}"
    }

    /** 由原文符号位字符判定零位符号：负号记 -1，其余记 +1。 */
    fun zeroSignOf(rawMantPart: String): Int =
        if (rawMantPart.startsWith("-")) -1 else 1

    /** 10 的整数次幂；负指数走除法（BigDecimal.pow 不接受负指数），定标 50 位防截断。 */
    fun tenPower(exp: Int): BigDecimal =
        if (exp >= 0) {
            BigDecimal.TEN.pow(exp)
        } else {
            BigDecimal.ONE.divide(BigDecimal.TEN.pow(-exp), 50, RoundingMode.HALF_UP)
        }
}
