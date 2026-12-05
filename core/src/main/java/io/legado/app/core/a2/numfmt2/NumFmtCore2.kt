package io.legado.app.core.a2.numfmt2

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * 数字格式核心件：千分位分组、小数位与舍入档、科学计数、分组宽度可配。
 *
 * 口径：舍入走 BigDecimal 显式 RoundingMode，不串 String.format 的 Locale 默认行为；
 * 分组 / 小数位拆字全部手拼，分隔符由入参显式给出；非有限数与负小数位判 INVALID。
 */
object NumFmtCore2 {

    /**
     * 格式化一个有限数。
     *
     * @param value 待格式化数值
     * @param decimals 保留小数位；<0 判 INVALID
     * @param groupWidth 分组宽度；<1 推定回默认 3 位，标 ASSUMED
     * @param groupSep 分组分隔符
     * @param decimalSep 小数点分隔符
     * @param mode 舍入档
     * @param scientific true 走科学计数（尾数 + e + 指数），false 走千分位分组
     */
    fun format(
        value: Double,
        decimals: Int = 2,
        groupWidth: Int = NumFmtRules2.DEFAULT_GROUP_WIDTH,
        groupSep: Char = ',',
        decimalSep: Char = '.',
        mode: RoundMode2 = RoundMode2.HALF_UP,
        scientific: Boolean = false,
    ): FmtOut2 {
        val raw = value.toString()
        if (value.isNaN() || value.isInfinite()) {
            return FmtOut2(raw, null, FmtMark2.INVALID, "非有限数（NaN / 无穷），不可格式化")
        }
        if (decimals < 0) {
            return FmtOut2(raw, null, FmtMark2.INVALID, "小数位不能为负")
        }

        var mark = FmtMark2.PLAIN
        var issue: String? = null
        var width = groupWidth
        if (width < 1) {
            mark = FmtMark2.ASSUMED
            width = NumFmtRules2.DEFAULT_GROUP_WIDTH
            issue = "分组宽度非法，推定回默认 $width 位"
        }

        val bd = BigDecimal.valueOf(value).setScale(
            decimals, NumFmtRules2.toRoundingMode(mode)
        )
        val text = if (scientific) {
            formatScientific(bd, decimals)
        } else {
            formatPlain(bd, decimals, width, groupSep, decimalSep)
        }
        return FmtOut2(raw, text, mark, issue)
    }

    /** 普通千分位分组：符号 → 分组整数位 → 小数位。 */
    private fun formatPlain(
        bd: BigDecimal,
        decimals: Int,
        width: Int,
        groupSep: Char,
        decimalSep: Char,
    ): String {
        val sign = if (bd < BigDecimal.ZERO) "-" else ""
        val abs = bd.abs()
        val (intPart, fracPart) = NumFmtRules2.splitIntegerFraction(abs, decimals)
        val grouped = NumFmtRules2.groupDigits(intPart, width, groupSep)
        return sign + grouped + if (fracPart.isEmpty()) "" else decimalSep + fracPart
    }

    /** 科学计数：尾数定标到 decimals，指数按十进制位数迁移；尾数进位到 10 时指数补一。 */
    private fun formatScientific(bd: BigDecimal, decimals: Int): String {
        if (bd.compareTo(BigDecimal.ZERO) == 0) {
            return if (decimals > 0) "0.${"0".repeat(decimals)}e0" else "0e0"
        }
        var exp = 0
        var mant = bd.abs()
        while (mant >= BigDecimal.TEN) {
            mant = mant.movePointLeft(1)
            exp++
        }
        while (mant < BigDecimal.ONE && mant != BigDecimal.ZERO) {
            mant = mant.movePointRight(1)
            exp--
        }
        mant = mant.setScale(decimals, RoundingMode.HALF_UP)
        if (mant >= BigDecimal.TEN) {
            mant = mant.movePointLeft(1)
            exp++
        }
        val sign = if (bd < BigDecimal.ZERO) "-" else ""
        val (intPart, fracPart) = NumFmtRules2.splitIntegerFraction(mant, decimals)
        val mantissa = if (fracPart.isEmpty()) intPart else "$intPart.$fracPart"
        return sign + mantissa + "e" + exp
    }
}
