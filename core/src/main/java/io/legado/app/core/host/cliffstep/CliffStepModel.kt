package io.legado.app.core.host.cliffstep

/**
 * cliffstep 纯数据模型：五阶分层的阶别、阶带与输入网格。
 * 本层只承载数据与维度校验，落阶算法在 Host。
 */

/** 五阶高程分层：谷、坡、缓、陡、崖，序号由低到高，便于按区间比较与排序。 */
enum class StepLevel(val code: Int, val label: String, val description: String) {
    VALLEY(0, "谷", "低洼谷底，高程最低一阶"),
    SLOPE(1, "坡", "缓坡过渡带，次于谷底"),
    GENTLE(2, "缓", "平缓坡面，居中一阶"),
    STEEP(3, "陡", "陡坡带，高程偏高"),
    CLIFF(4, "崖", "陡崖绝壁，高程最高一阶");

    companion object {
        /** 序号反查阶别；越界序号兜底到缓阶，避免落阶失败时返回空枚举。 */
        fun byCode(code: Int): StepLevel = entries.firstOrNull { it.code == code } ?: GENTLE

        /** 按序号返回有序阶别列表，保证边界构造与直方图遍历顺序一致。 */
        fun ordered(): List<StepLevel> = entries.sortedBy { it.code }
    }
}

/** 一个阶带：下界含、上界不含（最高阶上界含）；等值归属规则由 Host 写死。 */
data class StepBand(val level: StepLevel, val lowerM: Double, val upperM: Double) {
    /** 带宽：上界减下界；全平时带宽退化为零，调用方据此识别退化阶带。 */
    val widthM: Double
        get() = upperM - lowerM

    /**
     * 判定高程是否落在带内。
     * closedUpper 为真时上界闭区间（崖阶用）；其余带左闭右开，等值上界归上一阶。
     */
    fun contains(h: Double, closedUpper: Boolean): Boolean {
        val belowUpper = if (closedUpper) h <= upperM else h < upperM
        return h >= lowerM && belowUpper
    }

    /** 带宽占总起伏的比例；总起伏非有限或为零时记零，避免 NaN/无穷穿过夹紧进展示层。 */
    fun widthRatioOf(range: Double): Double {
        if (!range.isFinite() || range <= 0.0) return 0.0
        return (widthM / range).coerceIn(0.0, 1.0)
    }
}

/** 分层错误码：OK 为有效；其余分支返回非空快照，不抛异常。 */
enum class StepError {
    OK,
    EMPTY_GRID,
    BAD_DIMS,
    ALL_NAN
}

/** 分层输入网格：行列与二维表一致；NaN 视为缺测，落阶时跳过。 */
data class StepGrid(
    val rows: Int,
    val cols: Int,
    val heights: List<List<Double>>
) {
    /** 不变量：行列数为正且每行等长；不满足按 BAD_DIMS 处理。 */
    val isValidDims: Boolean
        get() {
            if (rows <= 0 || cols <= 0) return false
            if (heights.size != rows) return false
            return heights.all { it.size == cols }
        }

    /** 有效高程点数量；缺测点（NaN/±Inf）不计入直方图。 */
    val validCount: Int
        get() = heights.flatten().count { it.isFinite() }

    /** 缺测点数量（NaN/±Inf）；与有效点之和应等于总单元数，供自检核对总量守恒。 */
    val nanCount: Int
        get() = heights.flatten().count { !it.isFinite() }

    /** 总单元数（含缺测）；空表记零。 */
    val cellCount: Int
        get() = rows * cols

    /** 按坐标取高程；越界或缺测返回 NaN，调用方跳过。 */
    fun at(row: Int, col: Int): Double {
        if (row < 0 || row >= rows || col < 0 || col >= cols) return Double.NaN
        return heights[row].getOrNull(col) ?: Double.NaN
    }

    /** 收集有效点；缺测点不进入落阶候选。 */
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

    /** 行主序展开全部有效高程；供 Host 一次性做边界与覆盖统计。 */
    fun validSequence(): List<Double> = validCells().map { at(it.first, it.second) }

    /** 有效高程最小值；无有效点返回 NaN。 */
    fun finiteMin(): Double = validSequence().minOrNull() ?: Double.NaN

    /** 有效高程最大值；无有效点返回 NaN。 */
    fun finiteMax(): Double = validSequence().maxOrNull() ?: Double.NaN

    /** 有效高程均值；无有效点返回 NaN，供居中阶别参考。 */
    fun averageValid(): Double = if (validSequence().isEmpty()) Double.NaN else validSequence().average()
}
