package io.legado.app.core.text.layout.columnsweep

import kotlin.math.abs

/**
 * 松手吸附回执。
 *
 * @property col 吸附后列号（恒落在列边界）。
 * @property flag 裁决标记。
 */
data class SettleResult(val col: Int, val flag: Flag) {
    /** 吸附裁决：原地 / 前向一列 / 回退一列 / 非法阈值。 */
    enum class Flag { SETTLE_HERE, FORWARD, BACKWARD, INVALID }
}

/**
 * 抬手惯性吸附：低速原地吸到最近列边界，高速按速度方向进一列。
 *
 * 〔口径〕|velocity| < threshold 标 [SETTLE_HERE] 原地不动；≥ threshold 按方向进一列，
 * 前向 [FORWARD]、回退 [BACKWARD]；threshold ≤ 0 判 [INVALID] 回落原列，不拿零阈值乱判方向。
 * 〔不变量〕吸附后位置必须是列边界（首末列闭区间内的整列号），越首末列同样钳住。
 */
object Settle {

    /**
     * 算一次松手吸附。
     *
     * @param column 列几何；[cur] 当前列号；[velocity] 抬手惯性速度（有向 px/帧）；[threshold] 低速阈值。
     */
    fun settle(column: Column, cur: Int, velocity: Int, threshold: Int): SettleResult {
        if (!column.isValid || threshold <= 0) {
            val fallback = if (column.isValid) cur.coerceIn(0, column.count - 1) else 0
            return SettleResult(fallback, SettleResult.Flag.INVALID)
        }

        val here = cur.coerceIn(0, column.count - 1)
        val flag = when {
            abs(velocity) < threshold -> SettleResult.Flag.SETTLE_HERE
            velocity > 0 -> SettleResult.Flag.FORWARD
            else -> SettleResult.Flag.BACKWARD
        }
        val raw = when (flag) {
            SettleResult.Flag.SETTLE_HERE -> here
            SettleResult.Flag.FORWARD -> here + 1
            SettleResult.Flag.BACKWARD -> here - 1
            else -> here
        }
        val col = raw.coerceIn(0, column.count - 1)
        require(onBoundary(column, col)) { "settled column must lie on a column boundary" }
        return SettleResult(col, flag)
    }

    /** 列号是否落在边界上：整列号且在首末列闭区间内；边界位置即 col × step。 */
    internal fun onBoundary(column: Column, col: Int): Boolean = col in 0 until column.count
}
