package io.legado.app.core.host.archbridgestep

/**
 * 跨度分阶输入：只取计算跨径（米）。
 *
 * 为什么输入只留跨径：分阶是一维判定，荷载与桥宽属于排序口径，
 * 放在 weight 包处理，本包不重复承担双权重逻辑。
 */
data class ArchbridgeStepInput(
    val spanM: Double
)

/**
 * 单阶描述：阶位、标签、区间端点与适用说明，供图例与详情页直接渲染。
 *
 * 为什么把区间描述单独成类：判定结果只带自身区间，批次展示需要五阶完整刻度，
 * 描述类把刻度元数据集中一处，避免在宿主与统计层各写一份边界表。
 */
data class ArchbridgeStepBand(
    val index: Int,
    val label: String,
    val lowerBound: Double,
    val upperBound: Double,
    val description: String
)

/**
 * 分阶结果：阶位、标签、区间边界一并返回，调用方可以直接展示落在哪一档。
 *
 * 等值归属写死：边界值归入高阶（区间左闭右开，上界归属下一阶）。
 * 例如 20.0 归中跨、50.0 归大跨、120.0 归巨跨、300.0 归特跨。
 */
data class ArchbridgeStepResult(
    val code: Int,
    val message: String,
    /** 阶位 0 小 / 1 中 / 2 大 / 3 巨 / 4 特；非法入参为 -1。 */
    val stepIndex: Int,
    val label: String,
    val lowerBound: Double,
    val upperBound: Double,
    val spanM: Double
) {
    /** 是否为成功落阶记录；统计层只聚合 code 等于 OK 的条目。 */
    fun isOk(): Boolean = code == Companion.OK

    companion object {
        /** 入参合法，落阶成功。 */
        const val OK = 0

        /** 跨径非有限（NaN / 无穷）。 */
        const val ERR_NONFINITE = 1

        /** 跨径为负：尺寸量不能取负值。 */
        const val ERR_NEGATIVE = 2

        /** 小跨上界（米）：含本界，归中跨。 */
        const val BOUND_MID = 20.0

        /** 中跨上界（米）：含本界，归大跨。 */
        const val BOUND_BIG = 50.0

        /** 大跨上界（米）：含本界，归巨跨。 */
        const val BOUND_GIANT = 120.0

        /** 巨跨上界（米）：含本界，归特跨。 */
        const val BOUND_SPECIAL = 300.0

        /** 五阶标签，下标与 stepIndex 对齐。 */
        val LABELS = listOf("小跨", "中跨", "大跨", "巨跨", "特跨")

        /** 五阶适用说明，下标与阶位对齐。 */
        val DESCRIPTIONS = listOf(
            "田间与人行小桥，构造简单",
            "常规公路与乡道桥梁",
            "干线公路跨河桥梁",
            "大江大河与重要通道",
            "大型跨江跨海与枢纽桥梁"
        )
    }
}
