package io.legado.app.core.text.layout.ladder2

/**
 * 一处跳级：上一项直接跨到下一项，中间缺一级或多级。
 *
 * @property prevIndex 前一项在原序列中的序号（0 起）。
 * @property prevDepth 前一项层级。
 * @property currIndex 后一项在原序列中的序号（0 起）。
 * @property currDepth 后一项层级。
 */
data class Skip(
    val prevIndex: Int,
    val prevDepth: Int,
    val currIndex: Int,
    val currDepth: Int,
)

/**
 * 检级跳回执：跳级清单 + 空序列标记。
 *
 * @property skips 相邻两级之间的跳级记录；无跳级为空表。
 * @property empty 输入序列为空。
 */
data class JumpReport(
    val skips: List<Skip>,
    val empty: Boolean,
) {

    companion object {
        /**
         * 扫一条标题层级序列，判相邻两级是否跳级。
         *
         * 〔口径〕后进层级比前级深超过一级（depth 差 >1）记 [Skip]；层级回退（换新章）
         * 无论退几级都不报；空序列标 [empty]。
         */
        fun jump(sequence: List<Int>): JumpReport {
            if (sequence.isEmpty()) {
                return JumpReport(skips = emptyList(), empty = true)
            }

            val skips = mutableListOf<Skip>()
            for (i in 1 until sequence.size) {
                val prev = sequence[i - 1]
                val curr = sequence[i]
                if (curr - prev > 1) {
                    skips += Skip(
                        prevIndex = i - 1,
                        prevDepth = prev,
                        currIndex = i,
                        currDepth = curr,
                    )
                }
            }
            return JumpReport(skips = skips, empty = false)
        }
    }
}
