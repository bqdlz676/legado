package io.legado.app.core.host.sidehallstep

/**
 * 台基层阶注记模型：把台基高切为素土、单阶、双阶、三阶、须弥座五档，
 * 给出阶边界与落阶判定；非标准层级归属在此写死并注释口径。
 */

/** 单阶下界（米）：素土筑基与一层踏跺的分界 */
const val EDGE_SINGLE = 0.15
/** 双阶下界（米）：一层踏跺与两层踏跺的分界 */
const val EDGE_DOUBLE = 0.45
/** 三阶下界（米）：两层踏跺与三层踏跺的分界 */
const val EDGE_TRIPLE = 0.90
/** 须弥座下界（米）：三层踏跺与高级石座的分界 */
const val EDGE_SUMERU = 1.80

/** 五档台基层级；上界为开区间，边界值归入上一档，避免两档争抢同一高度 */
enum class StepTier(
    val label: String,
    val lower: Double,
    val upper: Double
) {
    /** 素土：无石砌台明，夯土筑基，高度不足一阶 */
    SOIL("素土", Double.NEGATIVE_INFINITY, EDGE_SINGLE),
    /** 单阶：一层踏跺，台明低矮 */
    SINGLE("单阶", EDGE_SINGLE, EDGE_DOUBLE),
    /** 双阶：两层踏跺，台明中等 */
    DOUBLE("双阶", EDGE_DOUBLE, EDGE_TRIPLE),
    /** 三阶：三层踏跺，台明高敞 */
    TRIPLE("三阶", EDGE_TRIPLE, EDGE_SUMERU),
    /** 须弥座：高级石砌束腰座，高度上限放开 */
    SUMERU("须弥座", EDGE_SUMERU, Double.POSITIVE_INFINITY);

    /** 判断高度是否落在本档闭下开上区间内；NaN 不落入任何档 */
    fun contains(height: Double): Boolean =
        height >= lower && height < upper

    /** 档序：素土为零，逐级递增到须弥座，供层级比较与归一化使用 */
    val ordinalIndex: Int get() = ordinal
}

/** 落阶结论码：正常落档、人工强制、非数兜底、负高兜底分别标记 */
enum class StepCode {
    /** 高度有限且落在标准区间，落档可信 */
    OK,
    /** 调用方人工指定层级，边界不随高度判定 */
    OK_FORCED,
    /** 高度为 NaN 或无穷大，按残损数据兜底归素土 */
    ERR_NAN,
    /** 高度为负，非标准层级，写死归素土并标记异常 */
    WARN_NEGATIVE
}

/**
 * 落阶输入。
 * @param height 台基高（米）
 * @param forced 人工指定层级；非空时覆盖高度判定，用于考证后人工归档
 */
data class StepInput(
    val height: Double,
    val forced: StepTier? = null
)

/**
 * 落阶结果。
 * @param tier 判定层级
 * @param lower 该档下界（米）
 * @param upper 该档上界（米）
 * @param normalized 是否为标准层级；兜底与强制归属均记为非标准
 * @param code 落阶结论码
 * @param note 人读说明，标注归属口径与异常原因
 */
data class StepResult(
    val tier: StepTier,
    val lower: Double,
    val upper: Double,
    val normalized: Boolean,
    val code: StepCode,
    val note: String
)

/** 层级分布条目：记录某一档内的落阶数量 */
data class StepTierCount(val tier: StepTier, val count: Int)

/** 层级均值条目：记录某一档内台基高的算术均值 */
data class StepTierMean(val tier: StepTier, val meanHeight: Double)

/**
 * 层级汇总条目：一档内的数量、均值、最低与最高高度，供批次对照表使用。
 * @param tier 层级
 * @param count 条目数
 * @param meanHeight 平均高度（米）
 * @param minHeight 最低高度（米）
 * @param maxHeight 最高高度（米）
 */
data class StepTierSummary(
    val tier: StepTier,
    val count: Int,
    val meanHeight: Double,
    val minHeight: Double,
    val maxHeight: Double
)

/**
 * 诊断条目：定位高度字段并说明落档异常原因。
 * @param field 字段名
 * @param issue 人读原因
 * @param code 对应结论码
 */
data class StepDiagnosis(val field: String, val issue: String, val code: StepCode)

/**
 * 层级进阶链：从素土逐级升到当前档，用于展示台基抬升路径。
 * @param tier 当前档
 * @param chain 由素土到当前档的层级序列，含当前档
 */
data class StepChain(val tier: StepTier, val chain: List<StepTier>)

/**
 * 阶边界条目：描述一条阶边上下相邻的两档，供边界对照表使用。
 * @param edge 边界高度（米）
 * @param lowerTier 边界以下档位
 * @param upperTier 边界以上档位，边界值归入此档
 */
data class TierEdge(val edge: Double, val lowerTier: StepTier, val upperTier: StepTier)

/**
 * 层级趋势条目：记录批次内层级序数的均值与高低极差。
 * @param meanOrdinal 平均层级序数
 * @param minOrdinal 最低层级序数
 * @param maxOrdinal 最高层级序数
 * @param spread 高低极差
 */
data class TierTrend(
    val meanOrdinal: Double,
    val minOrdinal: Int,
    val maxOrdinal: Int,
    val spread: Int
)

/**
 * 结论码标签条目：结论码与人读名称成对记录，供统计列表展示。
 * @param code 结论码
 * @param label 人读名称
 */
data class StepCodeLabel(val code: StepCode, val label: String)
