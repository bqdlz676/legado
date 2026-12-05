package io.legado.app.core.a2.rate2

import kotlin.math.pow

/**
 * 比率与增长内核：同环比、复合增长、除零与负基三态标注、比例归一。
 *
 * 纯计算：无 IO、无线程、无可变全局；入参只读，回执为不可变 data class。
 * 除零不抛异常，返 NaN 占位并标 INVALID；负基照算代数比但标 ASSUMED，不冒充增长口径。
 */
object Rate2 {

    /** 环比：当期对上期的变化率。 */
    fun periodOverPeriod(current: Double, base: Double): Rate2Result =
        linearRatio(RateKind2.PERIOD_OVER_PERIOD, current, base, label = "环比")

    /** 同比：当期对上年同期的变化率；公式口径与环比一致，体例标签不同。 */
    fun yearOnYear(current: Double, base: Double): Rate2Result =
        linearRatio(RateKind2.YEAR_ON_YEAR, current, base, label = "同比")

    /**
     * 复合年均增长率：CAGR = (末期 / 首期)^(1/期数) − 1。
     * 期数 ≤0 判 INVALID；首期为零除零判 INVALID；首期为负或首末期异号判 ASSUMED，
     * 复增长率返 NaN 占位，不伪造实数根。
     */
    fun compoundGrowth(first: Double, last: Double, periods: Int): Rate2Result {
        if (periods <= 0) {
            return Rate2Result(
                kind = RateKind2.COMPOUND_GROWTH,
                base = first,
                current = last,
                ratio = Double.NaN,
                growth = Double.NaN,
                mark = Mark2.INVALID,
                note = "期数非正，复合增长不可估",
            )
        }
        if (first == 0.0) {
            return Rate2Result(
                kind = RateKind2.COMPOUND_GROWTH,
                base = first,
                current = last,
                ratio = Double.NaN,
                growth = Double.NaN,
                mark = Mark2.INVALID,
                note = "首期为零，除零不可比",
            )
        }
        if (first < 0.0 || last * first < 0.0) {
            return Rate2Result(
                kind = RateKind2.COMPOUND_GROWTH,
                base = first,
                current = last,
                ratio = last / first,
                growth = Double.NaN,
                mark = Mark2.ASSUMED,
                note = "首期为负或首末期异号，复合增长不可解释",
            )
        }
        val ratio = last / first
        val cagr = ratio.pow(1.0 / periods) - 1.0
        return Rate2Result(
            kind = RateKind2.COMPOUND_GROWTH,
            base = first,
            current = last,
            ratio = ratio,
            growth = cagr,
            mark = Mark2.PLAIN,
            note = "复合年均增长率",
        )
    }

    /**
     * 占比归一：负项先钳 0（CLAMPED），再按钳后合计归一到和为 1。
     * 空分项或钳后合计 ≤0 判 INVALID，normalized 为空列表，不除零。
     */
    fun proportions(parts: List<Double>): Proportion2 {
        if (parts.isEmpty()) {
            return Proportion2(
                parts = emptyList(),
                normalized = emptyList(),
                total = 0.0,
                mark = Mark2.INVALID,
            )
        }
        val hasNegative = parts.any { it < 0.0 }
        val clipped = parts.map { if (it < 0.0) 0.0 else it }
        val total = clipped.sum()
        if (total <= 0.0) {
            return Proportion2(
                parts = parts,
                normalized = emptyList(),
                total = 0.0,
                mark = Mark2.INVALID,
            )
        }
        val normalized = clipped.map { it / total }
        return Proportion2(
            parts = parts,
            normalized = normalized,
            total = total,
            mark = if (hasNegative) Mark2.CLAMPED else Mark2.PLAIN,
        )
    }

    /** 线性比率公用分支：除零 INVALID，负基 ASSUMED，正基 PLAIN。 */
    private fun linearRatio(
        kind: RateKind2,
        current: Double,
        base: Double,
        label: String,
    ): Rate2Result {
        if (base == 0.0) {
            return Rate2Result(
                kind = kind,
                base = base,
                current = current,
                ratio = Double.NaN,
                growth = Double.NaN,
                mark = Mark2.INVALID,
                note = "${label}基数为零，除零不可比",
            )
        }
        if (base < 0.0) {
            val ratio = current / base
            return Rate2Result(
                kind = kind,
                base = base,
                current = current,
                ratio = ratio,
                growth = ratio - 1.0,
                mark = Mark2.ASSUMED,
                note = "${label}基数为负，符号不可解释为增长",
            )
        }
        val ratio = current / base
        return Rate2Result(
            kind = kind,
            base = base,
            current = current,
            ratio = ratio,
            growth = ratio - 1.0,
            mark = Mark2.PLAIN,
            note = label,
        )
    }
}
