package io.legado.app.core.host.peakform

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * peakform 状态机与计算层：接收高程网格，输出山脊线走向、坡度极值与起伏度。
 * 越界与非法输入一律转成错误码写入快照，不向调用方抛异常。
 */

/** 状态机阶段：IDLE 待输入 → VALIDATING 校验维度 → COMPUTING 采样计算 → DONE / FAILED。 */
enum class FormState { IDLE, VALIDATING, COMPUTING, DONE, FAILED }

/** 低于该高程视为不合理地形（挑战者深渊约 -11000 米），触发 OUT_OF_RANGE 而不是参与统计。 */
private const val MIN_PLAUSIBLE_ELEVATION = -11000.0

class PeakFormHost(
    /** 网格点间距（米）；坡度按高差除以间距折算，间距取 1 米时即高差比值。 */
    private val cellSpacingM: Double = 1.0
) {
    var state: FormState = FormState.IDLE
        private set

    var lastStats: PeakFormStats = emptyStats(FormError.OK)
        private set

    /** 入口：任给网格，返回一份非空快照；重复调用同网格结果一致（幂等）。 */
    fun compute(grid: FormGrid): PeakFormStats {
        state = FormState.VALIDATING
        val err = validate(grid)
        if (err != FormError.OK) {
            state = FormState.FAILED
            lastStats = emptyStats(err)
            return lastStats
        }
        state = FormState.COMPUTING
        val stats = analyze(grid)
        state = FormState.DONE
        lastStats = stats
        return stats
    }

    /** 维度与高程合理性校验；顺序即兜底优先级：先空表，再形状，再缺测，再越界。 */
    private fun validate(grid: FormGrid): FormError {
        if (grid.rows <= 0 || grid.cols <= 0 || grid.heights.isEmpty()) return FormError.EMPTY_GRID
        if (!grid.isValidDims) return FormError.BAD_DIMS
        if (grid.validCount == 0) return FormError.ALL_NAN
        val tooDeep = grid.validCells().any { it.heightM < MIN_PLAUSIBLE_ELEVATION }
        return if (tooDeep) FormError.OUT_OF_RANGE else FormError.OK
    }

    /** 核心采样：起伏度、双向坡度极值/均值、山脊点、隆起量与走向的圆形平均。 */
    private fun analyze(grid: FormGrid): PeakFormStats {
        val cells = grid.validCells()
        var minH = Double.POSITIVE_INFINITY
        var maxH = Double.NEGATIVE_INFINITY
        for (cell in cells) {
            minH = minOf(minH, cell.heightM)
            maxH = maxOf(maxH, cell.heightM)
        }
        val relief = maxH - minH

        val slopes = collectSlopes(grid)
        val maxSlope = slopes.maxOrNull() ?: 0.0
        val meanSlope = if (slopes.isEmpty()) 0.0 else slopes.average()

        val ridgeCells = collectRidges(grid)
        val prominence = ridgeProminence(grid, ridgeCells)
        val aspect = meanRidgeAspect(grid, ridgeCells)
        val cardinal = cardinalLabel(aspect)

        return PeakFormStats(
            error = FormError.OK,
            validCellCount = cells.size,
            nanCount = grid.nanCount,
            ridgeCellCount = ridgeCells.size,
            ridgeProminenceSum = prominence,
            slopePairCount = slopes.size,
            dominantAspectDeg = aspect,
            cardinalDirection = cardinal,
            maxSlope = maxSlope,
            meanSlope = meanSlope,
            reliefM = relief,
            minM = minH,
            maxM = maxH,
            cellSpacingM = cellSpacingM
        )
    }

    /** 坡度取右、下两个方向的相邻高差绝对值除以点距；缺测邻点跳过该方向。 */
    private fun collectSlopes(grid: FormGrid): List<Double> {
        val out = ArrayList<Double>()
        for (r in 0 until grid.rows) {
            for (c in 0 until grid.cols) {
                val h = grid.at(r, c)
                if (!h.isFinite()) continue
                val right = grid.at(r, c + 1)
                if (right.isFinite()) out.add(abs(right - h) / cellSpacingM)
                val down = grid.at(r + 1, c)
                if (down.isFinite()) out.add(abs(down - h) / cellSpacingM)
            }
        }
        return out
    }

    /** 山脊判定：严格高于全部有效八邻域；边界点只与存在的邻点比较，平手不记为山脊。 */
    private fun collectRidges(grid: FormGrid): List<FormCell> {
        val out = ArrayList<FormCell>()
        for (r in 0 until grid.rows) {
            for (c in 0 until grid.cols) {
                val h = grid.at(r, c)
                if (!h.isFinite()) continue
                if (isRidge(grid, r, c, h)) out.add(FormCell(r, c, h))
            }
        }
        return out
    }

    private fun isRidge(grid: FormGrid, r: Int, c: Int, h: Double): Boolean {
        for (dr in -1..1) {
            for (dc in -1..1) {
                if (dr == 0 && dc == 0) continue
                val n = grid.at(r + dr, c + dc)
                if (n.isFinite() && h <= n) return false
            }
        }
        return true
    }

    /** 山脊隆起量：各山脊点相对有效邻点的正高差合计，作为峰体突出程度的代理。 */
    private fun ridgeProminence(grid: FormGrid, ridges: List<FormCell>): Double {
        var sum = 0.0
        for (ridge in ridges) {
            for (dr in -1..1) {
                for (dc in -1..1) {
                    if (dr == 0 && dc == 0) continue
                    val n = grid.at(ridge.row + dr, ridge.col + dc)
                    if (n.isFinite()) sum += maxOf(0.0, ridge.heightM - n)
                }
            }
        }
        return sum
    }

    /** 山脊走向：中央差分求梯度，坡向角按无向山脊折到 [0,180)，再做圆形平均抵消象限割裂。 */
    private fun meanRidgeAspect(grid: FormGrid, ridges: List<FormCell>): Double {
        if (ridges.isEmpty()) return 0.0
        var sumSin = 0.0
        var sumCos = 0.0
        for (ridge in ridges) {
            val angle = ridgeAspect(grid, ridge.row, ridge.col)
            val rad = Math.toRadians(angle)
            sumSin += sin(rad)
            sumCos += cos(rad)
        }
        if (sumSin == 0.0 && sumCos == 0.0) return 0.0
        val mean = Math.toDegrees(atan2(sumSin, sumCos))
        return foldHalfCircle(mean)
    }

    /** 单点坡向：左右、上下差分合成梯度；邻点缺测时退回单侧差分，仍缺则坡向为 0。 */
    private fun ridgeAspect(grid: FormGrid, r: Int, c: Int): Double {
        val h = grid.at(r, c)
        val left = grid.at(r, c - 1)
        val right = grid.at(r, c + 1)
        val up = grid.at(r - 1, c)
        val down = grid.at(r + 1, c)
        val dzdx = when {
            left.isFinite() && right.isFinite() -> (right - left) / 2.0
            right.isFinite() -> right - h
            left.isFinite() -> h - left
            else -> 0.0
        }
        val dzdy = when {
            up.isFinite() && down.isFinite() -> (down - up) / 2.0
            down.isFinite() -> down - h
            up.isFinite() -> h - up
            else -> 0.0
        }
        if (dzdx == 0.0 && dzdy == 0.0) return 0.0
        return foldHalfCircle(Math.toDegrees(atan2(dzdx, dzdy)))
    }

    /** 无向山脊线没有箭头，把任意方向角折叠到 [0,180)，避免 179° 与 1° 被当成两条走向。 */
    private fun foldHalfCircle(deg: Double): Double {
        var a = deg % 180.0
        if (a < 0) a += 180.0
        return a
    }

    /** 走向归并为四组无向方位：南北、东北-西南、东西、西北-东南；22.5° 为一档分界。 */
    private fun cardinalLabel(aspect: Double): String {
        return when {
            aspect < 22.5 || aspect >= 157.5 -> "N-S"
            aspect < 67.5 -> "NE-SW"
            aspect < 112.5 -> "E-W"
            else -> "NW-SE"
        }
    }

    /** 错误快照：计数与统计量取零值默认，保证上层拿到的对象字段全部非空有限。 */
    private fun emptyStats(err: FormError): PeakFormStats = PeakFormStats(
        error = err,
        validCellCount = 0,
        nanCount = 0,
        ridgeCellCount = 0,
        ridgeProminenceSum = 0.0,
        slopePairCount = 0,
        dominantAspectDeg = 0.0,
        cardinalDirection = "N-S",
        maxSlope = 0.0,
        meanSlope = 0.0,
        reliefM = 0.0,
        minM = 0.0,
        maxM = 0.0,
        cellSpacingM = cellSpacingM
    )
}
