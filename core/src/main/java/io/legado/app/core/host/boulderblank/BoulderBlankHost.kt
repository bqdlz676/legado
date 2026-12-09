package io.legado.app.core.host.boulderblank

import kotlin.math.abs

/**
 * boulderblank 状态机与兜底层：对空网格、单点、全平、全 NaN、极高、极缓
 * 六种退化输入各返回确定对象；全程不返回 null、不抛异常。
 */

/** 状态机阶段：IDLE → CHECKING → CLASSIFIED / FALLBACK。 */
enum class BlankState { IDLE, CHECKING, CLASSIFIED, FALLBACK }

/** 极高阈值（米）：越过视为雪山极峰以外的异常高值，交上层走兜底渲染。 */
private const val EXTREME_HIGH_M = 8000.0

/** 极缓阈值：平均坡度低于该值视为近乎水平，单列极缓空态。 */
private const val EXTREME_LOW_SLOPE = 0.001

class BoulderBlankHost {
    var state: BlankState = BlankState.IDLE
        private set

    var lastStats: BoulderBlankStats = emptyStats(BlankKind.EMPTY)
        private set

    /** 对外暴露类别判定：上层只需空态类型时可直接取 kind，不必消费整份快照。 */
    fun kindOf(grid: BlankGrid): BlankKind = classify(grid).kind

    /** 入口：任给网格返回非空快照；同输入重复分类结果一致（幂等）。 */
    fun inspect(grid: BlankGrid): BoulderBlankStats {
        state = BlankState.CHECKING
        val report = classify(grid)
        state = if (report.kind == BlankKind.NORMAL) BlankState.CLASSIFIED else BlankState.FALLBACK
        lastStats = toStats(report)
        return lastStats
    }

    /**
     * 分类优先级（写死，顺序不可随意调换）：
     * 1. 形状空或非法 → EMPTY；2. 有效点为零 → ALL_NAN；3. 单点 → SINGLE；
     * 4. 全平 → FLAT；5. 极高 → EXTREME_HIGH；6. 极缓 → EXTREME_LOW_SLOPE；
     * 7. 其余 → NORMAL。先判结构再判数值，避免极值结论盖过空表事实。
     */
    private fun classify(grid: BlankGrid): BlankReport {
        val cellCount = grid.heights.flatten().size
        if (isShapeEmpty(grid)) {
            return buildReport(BlankKind.EMPTY, grid, 0.0, 0.0, 0.0, 0, "E_SHAPE", "网格为空或形状非法，按空态兜底")
        }
        if (isAllNan(grid)) {
            return buildReport(BlankKind.ALL_NAN, grid, 0.0, 0.0, 0.0, 0, "E_ALL_NAN", "高程全部缺测（NaN），不参与地形统计")
        }

        val min = grid.finiteMin()
        val max = grid.finiteMax()
        val (meanSlope, pairCount) = slopePairs(grid)

        if (isSingle(grid)) {
            return buildReport(BlankKind.SINGLE, grid, min, max, 0.0, 0, "E_SINGLE", "仅一个有效采样点，无邻域可比")
        }
        if (isFlat(min, max)) {
            return buildReport(BlankKind.FLAT, grid, min, max, 0.0, 0, "E_FLAT", "全部有效点高程相等，地形全平")
        }
        if (isExtremeHigh(max)) {
            return buildReport(BlankKind.EXTREME_HIGH, grid, min, max, meanSlope, pairCount, "E_HIGH", "最高高程越过极高阈值，走极高兜底")
        }
        if (isExtremeLowSlope(meanSlope)) {
            return buildReport(BlankKind.EXTREME_LOW_SLOPE, grid, min, max, meanSlope, pairCount, "E_LOW_SLOPE", "平均坡度低于极缓阈值，近乎水平")
        }
        return buildReport(BlankKind.NORMAL, grid, min, max, meanSlope, pairCount, "E_NORMAL", "常规地形，可进入正式渲染")
    }

    /** 形状判定：行列非正、二维表为空或各行不等长，都按空表兜底。 */
    private fun isShapeEmpty(grid: BlankGrid): Boolean {
        if (grid.rows <= 0 || grid.cols <= 0) return true
        if (grid.heights.isEmpty()) return true
        return !grid.isValidDims
    }

    /** 全缺测判定：有效点为零即全 NaN，不区分原本应有多少单元。 */
    private fun isAllNan(grid: BlankGrid): Boolean = grid.validCount == 0

    /** 单点判定：有效点恰为一个，邻域坡度无从算起。 */
    private fun isSingle(grid: BlankGrid): Boolean = grid.validCount == 1

    /** 全平判定：最大高程等于最小高程；浮点相等由上游数据保证，此处直接比较。 */
    private fun isFlat(min: Double, max: Double): Boolean = min == max

    /** 极高判定：最大高程严格高于阈值；等于阈值不判极高，边界归入正常。 */
    private fun isExtremeHigh(max: Double): Boolean = max > EXTREME_HIGH_M

    /** 极缓判定：平均坡度严格低于阈值；等于阈值不判极缓，边界归入正常。 */
    private fun isExtremeLowSlope(meanSlope: Double): Boolean = meanSlope < EXTREME_LOW_SLOPE

    /** 坡度样本：右、下两方向相邻高差绝对值；返回均值与样本对数，供离散度核对。 */
    private fun slopePairs(grid: BlankGrid): Pair<Double, Int> {
        val pairs = ArrayList<Double>()
        for (r in 0 until grid.rows) {
            for (c in 0 until grid.cols) {
                val h = grid.at(r, c)
                if (!h.isFinite()) continue
                val right = grid.at(r, c + 1)
                if (right.isFinite()) pairs.add(abs(right - h))
                val down = grid.at(r + 1, c)
                if (down.isFinite()) pairs.add(abs(down - h))
            }
        }
        val mean = if (pairs.isEmpty()) 0.0 else pairs.average()
        return Pair(mean, pairs.size)
    }

    /** 汇总报告：spread 为最大减最小；阈值回写进快照，便于上层复核判定边界。 */
    private fun buildReport(
        kind: BlankKind,
        grid: BlankGrid,
        min: Double,
        max: Double,
        meanSlope: Double,
        pairCount: Int,
        reason: String,
        note: String
    ): BlankReport {
        val spread = if (min.isNaN() || max.isNaN()) 0.0 else max - min
        val mean = if (grid.validCount == 0) 0.0 else grid.validSequence().average()
        val nanRatio = if (grid.cellCount == 0) 0.0 else grid.nanCount.toDouble() / grid.cellCount
        val flatness = if (spread <= 0.0) 1.0 else 1.0 / (1.0 + spread)
        return BlankReport(
            kind = kind,
            cellCount = grid.cellCount,
            validCount = grid.validCount,
            nanCount = grid.nanCount,
            minM = if (min.isNaN()) 0.0 else min,
            maxM = if (max.isNaN()) 0.0 else max,
            spreadM = spread,
            meanM = mean,
            nanRatio = nanRatio,
            flatnessRatio = flatness,
            meanSlope = meanSlope,
            slopePairCount = pairCount,
            highThresholdM = EXTREME_HIGH_M,
            lowSlopeThreshold = EXTREME_LOW_SLOPE,
            reasonCode = reason,
            note = note
        )
    }

    /** 报告转只读快照；字段一一对应，不做二次计算。 */
    private fun toStats(r: BlankReport): BoulderBlankStats = BoulderBlankStats(
        kind = r.kind,
        cellCount = r.cellCount,
        validCount = r.validCount,
        nanCount = r.nanCount,
        minM = r.minM,
        maxM = r.maxM,
        spreadM = r.spreadM,
        meanM = r.meanM,
        nanRatio = r.nanRatio,
        flatnessRatio = r.flatnessRatio,
        meanSlope = r.meanSlope,
        slopePairCount = r.slopePairCount,
        highThresholdM = r.highThresholdM,
        lowSlopeThreshold = r.lowSlopeThreshold,
        reasonCode = r.reasonCode,
        note = r.note
    )

    /** 错误/空态快照：零值默认，note 标明兜底原因。 */
    private fun emptyStats(kind: BlankKind): BoulderBlankStats = BoulderBlankStats(
        kind = kind,
        cellCount = 0,
        validCount = 0,
        nanCount = 0,
        minM = 0.0,
        maxM = 0.0,
        spreadM = 0.0,
        meanM = 0.0,
        nanRatio = 0.0,
        flatnessRatio = 1.0,
        meanSlope = 0.0,
        slopePairCount = 0,
        highThresholdM = EXTREME_HIGH_M,
        lowSlopeThreshold = EXTREME_LOW_SLOPE,
        reasonCode = "E_INIT",
        note = "尚未输入网格的初始空快照"
    )
}
