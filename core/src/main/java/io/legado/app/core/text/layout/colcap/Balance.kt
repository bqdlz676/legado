package io.legado.app.core.text.layout.colcap

/**
 * 多列均衡结果。
 *
 * 〔口径〕
 * - [unified]：取有效列中的最小容量作为统一容量；每列都按最小算，否则容量更大的
 *   那一列若按自身排，短列先溢、长列留白。
 * - [ragged]：有效列容量差超过可注入上限（默认 2 当量）标不齐，[raggedGap] 为最大减最小。
 * - [empty]：容量列表为空，或全部列都被跳过。
 * - [skippedCount]：负容量 / 非有限容量列数，这类脏值不进最小与差值复算。
 */
data class BalanceResult(
    val unified: Double,
    val minBound: Boolean,
    val ragged: Boolean,
    val raggedGap: Double,
    val empty: Boolean,
    val skippedCount: Int,
    val acceptedCount: Int,
)

/**
 * 多列容量均衡：以最窄一列为基准统一各列可放当量。
 */
class Balance(
    private val raggedThreshold: Double = DEFAULT_RAGGED_GAP,
) {

    /**
     * @param capacities 各列容量当量；负值或非有限判 invalid 跳过该列。
     */
    fun balance(capacities: List<Double>): BalanceResult {
        val accepted = capacities.filter { it.isFinite() && it >= 0.0 }
        val skipped = capacities.size - accepted.size

        if (accepted.isEmpty()) {
            return BalanceResult(
                unified = 0.0, minBound = false, ragged = false, raggedGap = 0.0,
                empty = true, skippedCount = skipped, acceptedCount = 0,
            )
        }

        val min = accepted.min()
        val max = accepted.max()
        val gap = max - min
        val ragged = gap > raggedThreshold + EPSILON
        return BalanceResult(
            unified = min, minBound = true, ragged = ragged, raggedGap = gap,
            empty = false, skippedCount = skipped, acceptedCount = accepted.size,
        )
    }

    companion object {
        /** 可注入容量差上限：超出即判列宽不齐，交排版层回收列宽或字号。 */
        const val DEFAULT_RAGGED_GAP: Double = 2.0
        private const val EPSILON = 1e-9
    }
}
