package io.legado.app.core.campaign.formation2

/**
 * 翼侧切分结果：左 / 中 / 右三翼，按列下标三段切分。
 *
 * @param left 左翼列（最左三分之一）
 * @param middle 中军列（夹在两翼之间）
 * @param right 右翼列（最右三分之一）
 */
data class FlankOutcome(
    val left: List<Int>,
    val middle: List<Int>,
    val right: List<Int>,
) {
    /** 三翼列数之和，用于复核兜底不丢列。 */
    val totalColumns: Int get() = left.size + middle.size + right.size
}

/**
 * 翼侧切分器：把一列列兵力按列下标切左 / 中 / 右。
 *
 * 口径与兜底：
 * - 列数 ≥3 时各取三分之一给左右翼，余下归中军；列数不足 3 时全部归中军，
 *   左翼右翼留空，保证不丢一列（窄阵不硬拆翼）。
 * - 空列表返三空列表，不抛异常。
 */
object Flank {

    /**
     * 按列切分。
     *
     * @param columns 逐列兵力表；下标即列序
     */
    fun split(columns: List<Int>): FlankOutcome {
        val n = columns.size
        if (n == 0) return FlankOutcome(emptyList(), emptyList(), emptyList())
        if (n < 3) return FlankOutcome(emptyList(), columns, emptyList())
        val third = n / 3
        val left = columns.subList(0, third)
        val right = columns.subList(n - third, n)
        val middle = columns.subList(third, n - third)
        return FlankOutcome(left, middle, right)
    }
}
