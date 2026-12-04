package io.legado.app.core.text.layout.columnsweep

import kotlin.math.abs
import kotlin.math.ceil

/**
 * 视口列平移回执。
 *
 * @property col 平移后列号（0 起，已钳在首末列闭区间内）。
 * @property moved 有向平移列数：前向为正、回退为负；still 记 0。
 * @property deltaPx 吸附后平移像素，恒为列边界整数倍（moved × step）。
 * @property flag 裁决标记。
 */
data class SweepResult(
    val col: Int,
    val moved: Int,
    val deltaPx: Int,
    val flag: Flag,
) {
    /** 平移裁决：整列对齐 / 原地 / 越首列 / 越末列 / 不足一列抬一整列 / 非法几何。 */
    enum class Flag { NORMAL, STILL, OVER_START, OVER_END, SNAPPED, INVALID }
}

/**
 * 视口沿横轴平移：拖动的连续位移在本层归一成整列跳变。
 *
 * 〔为什么必须落列边界〕视口若停在半列，每列首字会被切一半；故不足一列按一列算标 [SNAPPED]，
 * 不许停在半列。〔越界〕越过首列钳 0 标 [OVER_START]，越过末列钳末列标 [OVER_END]；
 * delta 为 0 标 [STILL] 原地不动。越界标记优先于 snapped：先说明翻出了哪一头，再谈取整。
 */
object Sweep {

    /**
     * 算一次平移。
     *
     * @param column 列几何；[deltaPx] 有向位移（前向正、回退负）；[cur] 当前列号。
     */
    fun sweep(column: Column, deltaPx: Int, cur: Int): SweepResult {
        if (!column.isValid) return SweepResult(0, 0, 0, SweepResult.Flag.INVALID)

        if (deltaPx == 0) {
            val here = cur.coerceIn(0, column.count - 1)
            return SweepResult(here, 0, 0, SweepResult.Flag.STILL)
        }

        val step = column.step
        val direction = if (deltaPx > 0) 1 else -1
        val whole = ceil(abs(deltaPx).toDouble() / step).toInt()
        val snapped = abs(deltaPx) % step != 0
        val raw = cur + direction * whole

        val flag = when {
            raw < 0 -> SweepResult.Flag.OVER_START
            raw > column.count - 1 -> SweepResult.Flag.OVER_END
            snapped -> SweepResult.Flag.SNAPPED
            else -> SweepResult.Flag.NORMAL
        }
        val col = raw.coerceIn(0, column.count - 1)
        val moved = col - cur
        return SweepResult(col, moved, moved * step, flag)
    }
}
