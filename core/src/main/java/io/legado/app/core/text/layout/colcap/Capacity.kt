package io.legado.app.core.text.layout.colcap

/**
 * 一列可放容量的折算结果（全角字当量口径）。
 *
 * 〔口径〕
 * - [capacity]：不越过列高的累计可放当量；几何量不可信时归 0。
 * - [remainderPx]：列高 − 已用像素；[overflow] 时为负，表示最后一格已经顶出列高。
 * - [requested]：输入格清单累加的总当量，供对账（含顶出列高的那一部分）。
 */
data class CapacityResult(
    val capacity: Double,
    val remainderPx: Double,
    val overflow: Boolean,
    val invalid: Boolean,
    val requested: Double,
)

/**
 * 列容量折算：把一串格单位按当量累加，判断能否整列放进给定列高。
 *
 * 为什么按当量而不是按像素逐格量：排版前还没有成行成列的实际字形，先以全角字当量
 * 占位；像素换算只在出口处做一次，避免每格各自取字号导致口径漂移。
 */
class Capacity {

    /**
     * 算一列能放多少全角字当量。
     *
     * @param colHeightPx 列高像素；≤0 或非有限判 [CapacityResult.invalid]，返 0。
     * @param fullCharPx 全角字像素尺寸；≤0 或非有限判 invalid，返 0。
     * @param cells 待折算格清单；累加超列高判 [CapacityResult.overflow]，返可放当量与剩余。
     */
    fun capacity(colHeightPx: Double, fullCharPx: Double, cells: List<Cell>): CapacityResult {
        val geometryBad = !colHeightPx.isFinite() || colHeightPx <= 0.0 ||
            !fullCharPx.isFinite() || fullCharPx <= 0.0
        if (geometryBad) {
            return CapacityResult(0.0, 0.0, overflow = false, invalid = true, requested = 0.0)
        }

        val maxEquiv = colHeightPx / fullCharPx
        var used = 0.0
        var requested = 0.0
        var overflow = false
        val epsilon = 1e-9

        for (cell in cells) {
            val cost = cell.cells
            requested += cost
            if (used + cost > maxEquiv + epsilon) {
                overflow = true
                break
            }
            used += cost
        }

        val remainderPx = colHeightPx - used * fullCharPx
        // 不变量：可放当量乘全角字尺寸不得越过列高（浮点余量内）；违例说明累加口径出错。
        check(used * fullCharPx <= colHeightPx + epsilon)
        return CapacityResult(used, remainderPx, overflow, invalid = false, requested)
    }
}
