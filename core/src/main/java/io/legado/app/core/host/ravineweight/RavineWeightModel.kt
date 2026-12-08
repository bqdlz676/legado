package io.legado.app.core.host.ravineweight

/**
 * ravineweight 纯数据模型：峰体候选、权重方案、得分分解与输入网格。
 * 本层只做承载与不变量约束，排序与归一化在 Host。
 */

/** 峰体候选：顶点坐标、顶点高程、体积代理量（邻域隆起合计）与局部平均坡度。 */
data class PeakBody(
    val id: Int,
    val row: Int,
    val col: Int,
    val summitM: Double,
    val volumeProxy: Double,
    val meanSlope: Double,
    val neighborCount: Int
) {
    /** 峰体是否有可比较邻域；孤立点维度退化，归一化时按满分处理。 */
    val hasNeighbors: Boolean
        get() = neighborCount > 0
}

/**
 * 可切权重方案：均衡 / 体积优先 / 坡度优先。
 * 两套倾向权重之外保留一套均衡档；wVolume + wSlope 恒为 1，便于加权归一。
 */
enum class WeightScheme(val wVolume: Double, val wSlope: Double, val label: String) {
    BALANCED(0.5, 0.5, "均衡"),
    VOLUME_FIRST(0.7, 0.3, "体积优先"),
    SLOPE_FIRST(0.3, 0.7, "坡度优先");

    /** 不变量：两个权重都在 [0,1] 且和为 1；新增方案时必须满足此约束。 */
    val weightsValid: Boolean
        get() = wVolume in 0.0..1.0 && wSlope in 0.0..1.0 &&
            (wVolume + wSlope) in 0.999..1.001
}

/** 单峰得分与贡献分解：归一化维度分、加权总分与两项绝对贡献额均落到明确区间。 */
data class WeightScore(
    val bodyId: Int,
    val volumeScore: Double,
    val slopeScore: Double,
    val volumeContribution: Double,
    val slopeContribution: Double,
    val totalScore: Double,
    val scheme: WeightScheme
) {
    /** 体积项对总分的贡献占比；坡度贡献 = 1 - volumeShare，便于做贡献分解展示。 */
    val volumeShare: Double
        get() = if (totalScore <= 0.0) 0.0 else volumeContribution / totalScore
}

/** 权重层错误码：OK 为有效；NO_PEAK 表示网格无局部高点，返回空排名而非崩溃。 */
enum class WeightError {
    OK,
    EMPTY_GRID,
    BAD_DIMS,
    ALL_NAN,
    NO_PEAK
}

/** 权重输入网格：行列与二维表一致；NaN 与 ±Inf 视为缺测，邻域计算时跳过。 */
data class WeightGrid(
    val rows: Int,
    val cols: Int,
    val heights: List<List<Double>>
) {
    /** 不变量：行列数为正且每行等长。 */
    val isValidDims: Boolean
        get() {
            if (rows <= 0 || cols <= 0) return false
            if (heights.size != rows) return false
            return heights.all { it.size == cols }
        }

    /** 有效高程点数量。 */
    val validCount: Int
        get() = heights.flatten().count { it.isFinite() }

    /** 缺测点数量；与有效点之和应等于总单元数。 */
    val nanCount: Int
        get() = heights.flatten().count { !it.isFinite() }

    /** 总单元数（含缺测）；空表记零。 */
    val cellCount: Int
        get() = rows * cols

    /** 按坐标取高程；越界或缺测返回 NaN。 */
    fun at(row: Int, col: Int): Double {
        if (row < 0 || row >= rows || col < 0 || col >= cols) return Double.NaN
        return heights[row].getOrNull(col) ?: Double.NaN
    }

    /** 行主序展开有效高程；供极值与均值统计复用。 */
    fun validSequence(): List<Double> {
        val out = ArrayList<Double>()
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val h = at(r, c)
                if (h.isFinite()) out.add(h)
            }
        }
        return out
    }
}
