package io.legado.app.core.host.cliffstep

/**
 * cliffstep 状态机与计算层：把有效高程切成谷/坡/缓/陡/崖五阶，
 * 给出阶边界、落阶判定、各阶计数与覆盖；等值归属规则在 assign 中写死。
 */

/** 状态机阶段：IDLE → VALIDATING → BANDING → DONE / FAILED。 */
enum class StepState { IDLE, VALIDATING, BANDING, DONE, FAILED }

/** 落阶规则说明：左闭右开，边界等值归入上一阶；最高阶闭区间到最大高程。 */
private const val RULE_NOTE = "区间左闭右开：h==上界归入上一阶；崖阶闭区间含最大高程；NaN 缺测不计。"

class CliffStepHost {
    var state: StepState = StepState.IDLE
        private set

    var lastStats: CliffStepStats = emptyStats(StepError.EMPTY_GRID)
        private set

    /** 入口：任给网格返回非空快照；同网格重复落阶结果一致。 */
    fun compute(grid: StepGrid): CliffStepStats {
        state = StepState.VALIDATING
        val err = validate(grid)
        if (err != StepError.OK) {
            state = StepState.FAILED
            lastStats = emptyStats(err)
            return lastStats
        }
        state = StepState.BANDING
        val stats = band(grid)
        state = StepState.DONE
        lastStats = stats
        return stats
    }

    /** 校验顺序：空表 → 形状 → 全缺测；任一不过即转错误分支。 */
    private fun validate(grid: StepGrid): StepError {
        if (grid.rows <= 0 || grid.cols <= 0 || grid.heights.isEmpty()) return StepError.EMPTY_GRID
        if (!grid.isValidDims) return StepError.BAD_DIMS
        return if (grid.validCount == 0) StepError.ALL_NAN else StepError.OK
    }

    /** 分层主流程：定 min/max → 等距切五阶 → 逐点落阶 → 汇总计数、覆盖与切点。 */
    private fun band(grid: StepGrid): CliffStepStats {
        val min = grid.finiteMin()
        val max = grid.finiteMax()
        val range = max - min
        val bands = buildBands(min, max, range)
        val cutPoints = buildCutPoints(min, range)

        val histogram = StepLevel.ordered().associateWith { 0 }.toMutableMap()
        val assignments = ArrayList<Int>()

        // 行主序遍历，assignments 与有效点顺序对齐，便于上层按坐标回查阶别。
        for ((r, c) in grid.validCells()) {
            val h = grid.at(r, c)
            val level = assign(h, min, max, range, bands)
            histogram[level] = (histogram[level] ?: 0) + 1
            assignments.add(level.code)
        }

        val coverage = buildCoverage(histogram, grid.validCount)
        val widest = widestBand(bands, histogram)
        val widths = bands.map { it.widthM }
        val emptyBands = bands.count { it.widthM <= 0.0 }

        return CliffStepStats(
            error = StepError.OK,
            bands = bands,
            histogram = histogram,
            coverage = coverage,
            assignments = assignments,
            cutPoints = cutPoints,
            validCount = grid.validCount,
            nanCount = grid.nanCount,
            minM = min,
            maxM = max,
            averageM = if (!min.isFinite()) 0.0 else grid.averageValid(),
            reliefM = range,
            bandWidths = widths,
            emptyBandCount = emptyBands,
            widestLevel = widest,
            levelCount = StepLevel.entries.size,
            cutPointCount = cutPoints.size,
            ruleNote = RULE_NOTE
        )
    }

    /** 构造五阶边界；全平时 range 为零，五阶退化为零宽带，落阶统一进缓阶。 */
    private fun buildBands(min: Double, max: Double, range: Double): List<StepBand> {
        if (range <= 0.0) {
            return StepLevel.ordered().map { StepBand(it, min, min) }
        }
        val step = range / StepLevel.entries.size
        return StepLevel.ordered().map { level ->
            val lower = min + level.code * step
            val upper = if (level == StepLevel.CLIFF) max else min + (level.code + 1) * step
            StepBand(level, lower, upper)
        }
    }

    /** 边界切点：四个内部分界点加两端 min/max，供轮廓线绘制取刻度。 */
    private fun buildCutPoints(min: Double, range: Double): List<Double> {
        if (range <= 0.0) return listOf(min)
        val step = range / StepLevel.entries.size
        val points = ArrayList<Double>()
        points.add(min)
        for (i in 1 until StepLevel.entries.size) points.add(min + i * step)
        points.add(min + range)
        return points
    }

    /** 覆盖率 = 该阶计数 / 有效点数；无有效点时各阶记零，避免除零。 */
    private fun buildCoverage(histogram: Map<StepLevel, Int>, total: Int): Map<StepLevel, Double> {
        if (total <= 0) return StepLevel.ordered().associateWith { 0.0 }
        return histogram.mapValues { (_, count) -> count.toDouble() / total }
    }

    /** 取计数最多的阶；平手时按阶别序号靠前者，保证结果确定可复现。 */
    private fun widestBand(bands: List<StepBand>, histogram: Map<StepLevel, Int>): StepLevel {
        return StepLevel.ordered().maxByOrNull { level ->
            (histogram[level] ?: 0) * 1000 - level.code
        } ?: StepLevel.GENTLE
    }

    /**
     * 落阶判定（写死规则）：
     * 1. h 等于最大高程直接归崖阶（闭区间）；
     * 2. 其余按等距间距求下标，左闭右开，h 恰等于某上界时下标落到上一阶；
     * 3. 浮点越界时夹到 0..4，防止边界抖动产生非法阶别。
     */
    private fun assign(
        h: Double,
        min: Double,
        max: Double,
        range: Double,
        bands: List<StepBand>
    ): StepLevel {
        if (range <= 0.0) return StepLevel.GENTLE
        if (h >= max) return StepLevel.CLIFF
        val raw = ((h - min) / range * StepLevel.entries.size).toInt()
        val code = raw.coerceIn(0, StepLevel.CLIFF.code)
        val level = StepLevel.byCode(code)
        // 双保险：若浮点把点压到带外下界，回退到其所在带，保证归属与边界一致。
        return bands.firstOrNull { band ->
            band.contains(h, band.level == StepLevel.CLIFF)
        }?.level ?: level
    }

    /** 错误快照：空直方图、空排名与零值默认；ruleNote 仍写出规则便于上层展示。 */
    private fun emptyStats(err: StepError): CliffStepStats {
        val emptyHist = StepLevel.ordered().associateWith { 0 }
        val emptyCover = StepLevel.ordered().associateWith { 0.0 }
        return CliffStepStats(
            error = err,
            bands = emptyList(),
            histogram = emptyHist,
            coverage = emptyCover,
            assignments = emptyList(),
            cutPoints = emptyList(),
            validCount = 0,
            nanCount = 0,
            minM = 0.0,
            maxM = 0.0,
            averageM = 0.0,
            reliefM = 0.0,
            bandWidths = emptyList(),
            emptyBandCount = 0,
            widestLevel = StepLevel.GENTLE,
            levelCount = StepLevel.entries.size,
            cutPointCount = 0,
            ruleNote = RULE_NOTE
        )
    }
}
