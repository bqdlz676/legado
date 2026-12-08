package io.legado.app.core.host.winnowingstep

/**
 * 脱粒净度五阶模型。
 * 口径：净度百分数切毛谷 / 粗扬 / 细扬 / 筛净 / 精选五阶，阶边界写死在枚举内，
 * 非标准净度（NaN、超界）的归属规则在 Host 中逐条注释说明。
 */

/** 五阶枚举：low 为含下界，high 为不含上界；PREMIUM 上界放开到无穷大。 */
enum class StepGrade(
    val code: String,
    val label: String,
    val low: Double,
    val high: Double
) {
    /** 毛谷：净度低于 60，脱粒后混杂穗轴、瘪粒最多的一档。 */
    ROUGH("rough", "毛谷", Double.NEGATIVE_INFINITY, 60.0),

    /** 粗扬：60 到 75，经一次风选但未过筛。 */
    COARSE("coarse", "粗扬", 60.0, 75.0),

    /** 细扬：75 到 85，风选两遍、细杂已大量去除。 */
    FINE("fine", "细扬", 75.0, 85.0),

    /** 筛净：85 到 95，过筛后粒径基本均一。 */
    CLEAN("clean", "筛净", 85.0, 95.0),

    /** 精选：95 及以上，可直接装袋入库的最高档。 */
    PREMIUM("premium", "精选", 95.0, Double.POSITIVE_INFINITY)
}

/** 原始净度样本：purityPct 为百分数，source 记录来源批次，便于追溯归属。 */
data class PuritySample(
    val purityPct: Double,
    val source: String
)

/** 落阶结果：保留原值、阶边界与归属说明；非标准归属在 note 中写清兜底理由。 */
data class StepResult(
    val grade: StepGrade,
    val purityPct: Double,
    val lowBound: Double,
    val highBound: Double,
    val note: String
)

/** 批次分布：各阶计数与占比，占比按全批样本数归一，空批记全零。 */
data class StepTally(
    val total: Int,
    val counts: Map<StepGrade, Int>,
    val ratios: Map<StepGrade, Double>
)

/** 阶间跃迁记录：从哪一阶到哪一阶、序差多少、是否相邻，供复盘工艺衔接。 */
data class StepTransition(
    val from: StepGrade,
    val to: StepGrade,
    val orderDelta: Int,
    val adjacent: Boolean
)

/** 报表行：阶标签、计数与占比固定一列一阶，便于界面与导出表格对齐。 */
data class GradeReportRow(
    val grade: StepGrade,
    val label: String,
    val count: Int,
    val ratio: Double
)

/** 边界常量：与枚举 low/high 同一出处，外部刻度标注只引用本对象，不另写魔法数。 */
object StepThreshold {
    /** 毛谷上界：低于 60 为毛谷。 */
    const val ROUGH_MAX = 60.0

    /** 粗扬上界：60 到 75 为粗扬。 */
    const val COARSE_MAX = 75.0

    /** 细扬上界：75 到 85 为细扬。 */
    const val FINE_MAX = 85.0

    /** 筛净上界：85 到 95 为筛净。 */
    const val CLEAN_MAX = 95.0

    /** 精选下界：95 及以上为精选。 */
    const val PREMIUM_MIN = 95.0

    /** 纯度百分制上限：超出按非法/超量程处理。 */
    const val PURITY_MAX = 100.0
}
