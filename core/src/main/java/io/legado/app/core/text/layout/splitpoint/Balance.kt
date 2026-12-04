package io.legado.app.core.text.layout.splitpoint

/**
 * 均分质量校对：各份字数、极差与悬殊比例。
 *
 * 〔口径〕极差 = 最大份 − 最小份；极差比例 = 极差 / 最大份（最大份为 0 时记 0）；
 * 比例超可注入上限标 [uneven]；任一份字数为 0 标 [emptyPiece] 必报；单份标 [single]。
 * 本层只读字数表，不回改切点。
 */
object Balance {

    /**
     * 一趟校对回执。
     *
     * @property pieceChars 各份字数，入参顺序原样保留。
     * @property maxChars 最大份字数。
     * @property minChars 最小份字数。
     * @property spread 最大份与最小份之差。
     * @property spreadRatio 极差比例（0..1）。
     * @property uneven 极差比例超上限，切点选得太悬殊。
     * @property emptyPiece 存在字数为 0 的份（不许出空份）。
     * @property single 份数为 1（切一份等于不切，无所谓均分）。
     */
    data class BalanceReport(
        val pieceChars: List<Int>,
        val maxChars: Int,
        val minChars: Int,
        val spread: Int,
        val spreadRatio: Double,
        val uneven: Boolean,
        val emptyPiece: Boolean,
        val single: Boolean,
    ) {

        companion object {

            /** 空输入兜底：全零、无标记，避免 0 被误读成跑过一趟无份。 */
            val EMPTY: BalanceReport = BalanceReport(
                pieceChars = emptyList(),
                maxChars = 0,
                minChars = 0,
                spread = 0,
                spreadRatio = 0.0,
                uneven = false,
                emptyPiece = false,
                single = false,
            )
        }
    }

    /**
     * 校对一份字数表。
     *
     * @param pieceChars 各份字数。
     * @param unevenLimit 极差比例上限（默认 0.5）；比例超出标 [BalanceReport.uneven]。
     */
    fun balance(pieceChars: List<Int>, unevenLimit: Double = 0.5): BalanceReport {
        if (pieceChars.isEmpty()) return BalanceReport.EMPTY
        val maxChars = pieceChars.maxOrNull() ?: 0
        val minChars = pieceChars.minOrNull() ?: 0
        val spread = maxChars - minChars
        val ratio = if (maxChars > 0) spread.toDouble() / maxChars else 0.0
        return BalanceReport(
            pieceChars = pieceChars,
            maxChars = maxChars,
            minChars = minChars,
            spread = spread,
            spreadRatio = ratio,
            uneven = ratio > unevenLimit,
            emptyPiece = pieceChars.any { it == 0 },
            single = pieceChars.size == 1,
        )
    }
}
