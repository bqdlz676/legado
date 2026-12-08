package io.legado.app.core.host.peakform

/**
 * peakform 纯数据模型：高程网格采样的承载与不变量校验。
 * 本层不做走向、坡度等任何地形计算；Host 状态机只信任通过维度校验的实例。
 */

/** 单个采样点：行、列、高程（米）。heightM 为 NaN 表示缺测，不当作 0 米参与计算。 */
data class FormCell(val row: Int, val col: Int, val heightM: Double) {
    /** 高程是否为有限数；NaN 与正负无穷都按缺测处理，不进入统计。 */
    val isFinite: Boolean
        get() = heightM.isFinite()
}

/** 计算结果码：OK 为有效结果；其余分支均可定位错误，Host 全程返回结果对象而不抛异常。 */
enum class FormError {
    OK,             // 采样有效，统计量可用
    EMPTY_GRID,     // 网格无行或无列
    BAD_DIMS,       // 各行长度不一致，构不成矩形
    ALL_NAN,        // 有效高程点为零，无法计算走向与坡度
    OUT_OF_RANGE    // 高程越出约定地形区间（如海沟以下的不合理负值）
}

/** 高程网格：rows/cols 与内部二维表保持一致；NaN 是缺测标记，不是非法值。 */
data class FormGrid(
    val rows: Int,
    val cols: Int,
    val heights: List<List<Double>>
) {
    /** 不变量：行列数为正，且每一行长度都等于 cols；不满足则下游按 BAD_DIMS 处理。 */
    val isValidDims: Boolean
        get() {
            if (rows <= 0 || cols <= 0) return false
            if (heights.size != rows) return false
            return heights.all { it.size == cols }
        }

    /** 有效（有限）高程点数量；缺测点在坡度/走向计算中跳过，而不是按零米折算。 */
    val validCount: Int
        get() = heights.flatten().count { it.isFinite() }

    /** 缺测点数量；与有效点之和应等于总单元数，供自检核对守恒。 */
    val nanCount: Int
        get() = heights.flatten().count { !it.isFinite() }

    /** 总单元数（含缺测）；空表记零。 */
    val cellCount: Int
        get() = rows * cols

    /** 按坐标取高程；越界或缺测返回 NaN，调用方据此跳过，避免下标越界异常。 */
    fun at(row: Int, col: Int): Double {
        if (row < 0 || row >= rows || col < 0 || col >= cols) return Double.NaN
        return heights[row].getOrNull(col) ?: Double.NaN
    }

    /** 收集所有有效点坐标，供 Host 一次性遍历；缺测点不进入候选集合。 */
    fun validCells(): List<FormCell> {
        val out = ArrayList<FormCell>()
        for (r in 0 until rows) {
            val line = heights.getOrNull(r) ?: continue
            for (c in 0 until cols) {
                val h = line.getOrNull(c) ?: Double.NaN
                if (h.isFinite()) out.add(FormCell(r, c, h))
            }
        }
        return out
    }

    /** 行主序展开有效高程；供极值与离散度统计复用。 */
    fun validSequence(): List<Double> = validCells().map { it.heightM }

    /** 有效高程的最小值；无有效点返回 NaN，由 Host 换算成安全默认值。 */
    fun finiteMin(): Double = validSequence().minOrNull() ?: Double.NaN

    /** 有效高程的最大值；无有效点返回 NaN，由 Host 换算成安全默认值。 */
    fun finiteMax(): Double = validSequence().maxOrNull() ?: Double.NaN

    /** 起伏幅度（最大减最小）；无有效点返回 NaN。 */
    fun elevationSpread(): Double {
        val min = finiteMin()
        val max = finiteMax()
        return if (min.isNaN() || max.isNaN()) Double.NaN else max - min
    }
}
