package io.legado.app.core.host.boulderblank

/**
 * boulderblank 纯数据模型：空态分类枚举、输入网格与兜底报告结构。
 * 本层只承载数据；分类优先级与阈值在 Host 写死。
 */

/** 六类退化输入外加正常态；分类按 Host 中的优先级顺序命中。 */
enum class BlankKind(val label: String) {
    EMPTY("空网格"),            // 无行无列或形状非法
    SINGLE("单点"),             // 仅一个有效点
    FLAT("全平"),               // 全部有效点高程相等
    ALL_NAN("全缺测"),          // 有效点为零（全缺测）
    EXTREME_HIGH("极高"),       // 最高高程越过极高阈值
    EXTREME_LOW_SLOPE("极缓"),  // 平均坡度低于极缓阈值
    NORMAL("正常")              // 常规地形
}

/** 空态输入网格：行列与二维表一致；NaN 视为缺测。 */
data class BlankGrid(
    val rows: Int,
    val cols: Int,
    val heights: List<List<Double>>
) {
    /** 不变量：行列数为正且每行等长；形状非法按 EMPTY 兜底。 */
    val isValidDims: Boolean
        get() {
            if (rows <= 0 || cols <= 0) return false
            if (heights.size != rows) return false
            return heights.all { it.size == cols }
        }

    /** 有效高程点数量；缺测点不参与分类与统计。 */
    val validCount: Int
        get() = heights.flatten().count { it.isFinite() }

    /** 缺测点数量；与有效点之和应等于总单元数，供自检核对守恒。 */
    val nanCount: Int
        get() = heights.flatten().count { !it.isFinite() }

    /** 总单元数（含缺测）；空表记零。 */
    val cellCount: Int
        get() = rows * cols

    /** 行列尺寸对，便于上层按尺寸分支而不必分别读 rows/cols。 */
    val dimensions: Pair<Int, Int>
        get() = rows to cols

    /** 按坐标取高程；越界或缺测返回 NaN。 */
    fun at(row: Int, col: Int): Double {
        if (row < 0 || row >= rows || col < 0 || col >= cols) return Double.NaN
        return heights[row].getOrNull(col) ?: Double.NaN
    }

    /** 有效点坐标列表；供 Host 一次性遍历求极值与坡度。 */
    fun validCells(): List<Pair<Int, Int>> {
        val out = ArrayList<Pair<Int, Int>>()
        for (r in 0 until rows) {
            val line = heights.getOrNull(r) ?: continue
            for (c in 0 until cols) {
                val cell = line.getOrNull(c)
                if (cell == null || !cell.isFinite()) continue
                out.add(Pair(r, c))
            }
        }
        return out
    }

    /** 行主序展开有效高程；供极值与离散度统计复用。 */
    fun validSequence(): List<Double> = validCells().map { at(it.first, it.second) }

    /** 有效高程最小值；无有效点返回 NaN。 */
    fun finiteMin(): Double = validSequence().minOrNull() ?: Double.NaN

    /** 有效高程最大值；无有效点返回 NaN。 */
    fun finiteMax(): Double = validSequence().maxOrNull() ?: Double.NaN

    /** 有效高程均值；无有效点返回 NaN。 */
    fun averageValid(): Double = if (validSequence().isEmpty()) Double.NaN else validSequence().average()
}

/** 兜底报告：所有字段非空、数值有安全默认；任何退化输入都返回确定对象。 */
data class BlankReport(
    val kind: BlankKind,
    val cellCount: Int,
    val validCount: Int,
    val nanCount: Int,
    val minM: Double,
    val maxM: Double,
    val spreadM: Double,
    val meanM: Double,
    val nanRatio: Double,
    val flatnessRatio: Double,
    val meanSlope: Double,
    val slopePairCount: Int,
    val highThresholdM: Double,
    val lowSlopeThreshold: Double,
    val reasonCode: String,
    val note: String
) {
    /** 是否属于需要上层走空态渲染的退化类别。 */
    val isDegenerate: Boolean
        get() = kind != BlankKind.NORMAL
}
