package io.legado.app.core.host.layercarvestep

// 刻阶区间口径：边界数组、区间宽度、落阶上下界查询。
// 纯函数，不做合法性判定；判定只在 Host 发生。

/** 刻阶指标计算器。 */
object StepStatsCalculator {

    /** 四档边界，按刻深由浅到深排列。
     *  与 StepBound 保持同一顺序，Host 落阶时按下标递进比较。 */
    fun boundaries(): List<Double> = listOf(
        StepBound.B1,
        StepBound.B2,
        StepBound.B3,
        StepBound.B4
    )

    /** 某一阶的区间宽度。
     *  留青阶下界为 0；打磨阶无上界，宽度记正无穷，供展示时识别为开口阶。 */
    fun bandWidth(index: Int): Double {
        val b = boundaries()
        return when (index) {
            0 -> b[0] - 0.0
            1 -> b[1] - b[0]
            2 -> b[2] - b[1]
            3 -> b[3] - b[2]
            4 -> Double.POSITIVE_INFINITY
            else -> 0.0
        }
    }

    /** 某一阶的下界：留青从 0 起，其余取上一档边界。
     *  为什么下界不取上一档边界值本身：边界归属写死归低阶，
     *  高阶区间描述时仍以边界为起点，仅判定口径不同，二者不矛盾。 */
    fun lowerBound(index: Int): Double = when (index) {
        0 -> 0.0
        1 -> StepBound.B1
        2 -> StepBound.B2
        3 -> StepBound.B3
        4 -> StepBound.B4
        else -> 0.0
    }

    /** 某一阶的上界：透雕及以下取对应边界，打磨阶记正无穷。 */
    fun upperBound(index: Int): Double = when (index) {
        0 -> StepBound.B1
        1 -> StepBound.B2
        2 -> StepBound.B3
        3 -> StepBound.B4
        4 -> Double.POSITIVE_INFINITY
        else -> 0.0
    }

    /** 由阶索引组装区间指标；索引由 Host 判定给出，此处不再校验范围。 */
    fun forBand(index: Int): StepStats {
        val safeIndex = index.coerceIn(0, StepGrade.values().size - 1)
        return StepStats(
            grade = StepGrade.values()[safeIndex],
            bandIndex = safeIndex,
            lowerBound = lowerBound(safeIndex),
            upperBound = upperBound(safeIndex),
            bandWidth = bandWidth(safeIndex)
        )
    }

    /** 零值回落：非法入参时给出留青阶零区间，字段确定非空。 */
    fun zero(): StepStats = StepStats(
        grade = StepGrade.LIU_QING,
        bandIndex = 0,
        lowerBound = 0.0,
        upperBound = 0.0,
        bandWidth = 0.0
    )

    /** 按索引取阶枚举；越界索引回落留青，避免上层数组下标越界。 */
    fun gradeByIndex(index: Int): StepGrade {
        val safe = index.coerceIn(0, StepGrade.values().size - 1)
        return StepGrade.values()[safe]
    }

    /** 区间端点对：下界与上界一并返回，供界面画刻度条使用。
     *  开口阶上界为正无穷，展示层需单独处理。 */
    fun bandInterval(index: Int): Pair<Double, Double> =
        lowerBound(index) to upperBound(index)

    /** 区间中点：闭口阶取上下界均值；开口阶取下界加一个阶距，
     *  不往无穷方向外推，保证中点可展示、可比较。 */
    fun bandMidpoint(index: Int): Double {
        val lower = lowerBound(index)
        val upper = upperBound(index)
        if (!upper.isFinite()) return lower + (lower - lowerBound(index - 1).coerceAtLeast(0.0))
        return (lower + upper) / 2.0
    }

    /** 是否开口阶：仅打磨阶无上界。 */
    fun isOpenBand(index: Int): Boolean = index == StepGrade.DA_MO.ordinal

    /** 刻深占测量上限的比例：供深浅分布图使用，不参与落阶判定。 */
    fun depthRatio(depth: Double): Double =
        if (StepBound.DEPTH_MAX > 0.0) (depth / StepBound.DEPTH_MAX).coerceIn(0.0, 1.0) else 0.0

    /** 五阶中文标签列表：按阶序排列，供批量渲染阶名。 */
    fun labels(): List<String> = StepGrade.values().map { it.label }

    /** 阶序权重：越深序号越大，供两条刻痕比较深浅。 */
    fun severity(index: Int): Int = gradeByIndex(index).severity

    /** 指标描述串：阶名加区间端点，供复盘日志同源展示。 */
    fun describe(stats: StepStats): String {
        val upper = if (stats.upperBound.isFinite()) {
            "≤ ${"%.1f".format(stats.upperBound)}"
        } else {
            "开口"
        }
        return "${stats.grade.label}阶，区间 ${"%.1f".format(stats.lowerBound)}–$upper 毫米"
    }

    /** 按阶索引取上边界；打磨阶返回正无穷，与区间口径一致。 */
    fun boundaryAt(index: Int): Double = upperBound(index)

    /** 按阶索引取常用刀具；越界回落平刀。 */
    fun toolOf(index: Int): String = gradeByIndex(index).tool

    /** 开口阶数量：当前仅打磨阶开口，返回值供刻度条绘制判断。 */
    fun openBandCount(): Int = StepGrade.values().count { it.ordinal == StepGrade.DA_MO.ordinal }

    /** 阶序权重列表：按浅到深排列，供排序与深浅比较复用同一套序号。 */
    fun severityOrder(): List<Int> = StepGrade.values().map { it.severity }

    /** 阶数只读口径：与 StepBound.GRADE_COUNT 对照，防止枚举与常量漂移。 */
    fun gradeCount(): Int = StepGrade.values().size

    /** 五阶描述符列表：按阶序组装区间端点与刀具，供界面一次性渲染阶档条。
     *  描述符只读数不判定，落阶仍以 Host 的 classify 为准。 */
    fun describeBands(): List<StepBandDesc> = StepGrade.values().map { grade ->
        val index = grade.ordinal
        StepBandDesc(
            grade = grade,
            lower = lowerBound(index),
            upper = upperBound(index),
            tool = grade.tool
        )
    }

    /** 批次刻深极差：通过件最深减最浅，空批次回落 0。
     *  极差反映一批料刻深跨度，不参与落阶判定。 */
    fun depthSpread(depths: List<Double>): Double {
        if (depths.isEmpty()) return 0.0
        return (depths.maxOrNull() ?: 0.0) - (depths.minOrNull() ?: 0.0)
    }

    /** 边界表长度只读口径：四档边界切五阶，新增边界必须同步枚举与判定分支。 */
    fun boundaryCount(): Int = boundaries().size

    /** 最浅一阶固定为留青；最深一阶固定为打磨，供排序首尾取值。 */
    fun shallowest(): StepGrade = StepGrade.LIU_QING

    /** 最深一阶枚举只读出口，与 describeBands 末项保持一致。 */
    fun deepestGrade(): StepGrade = StepGrade.DA_MO

    /** 四档边界只读列表出口，供刻度条画分界点，顺序由浅到深。 */
    fun boundaryList(): List<Double> = boundaries()
}
