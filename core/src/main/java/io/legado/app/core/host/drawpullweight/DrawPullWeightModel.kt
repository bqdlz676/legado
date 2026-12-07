package io.legado.app.core.host.drawpullweight

/**
 * 双权重排序模型：气道通畅度与工时两条线加权，输出综合分与贡献分解。
 * 仅作斗具工艺排序注记，不涉及任何使用说明。
 */

/** 通畅度合法区间（0–100）：越高越通畅；越界条目在 Host 拒收。 */
const val OPENNESS_MIN = 0.0
const val OPENNESS_MAX = 100.0

/** 工时合法区间（分钟）：下限 0，上限 600；超时条目拒收。 */
const val LABOR_MIN_MIN = 0.0
const val LABOR_MAX_MIN = 600.0

/** 工时区间退化为零时的中性归一化分：不偏不倚，避免全同工时被压成零分。 */
const val NEUTRAL_SCORE = 50.0

/** 权重方案：均衡（通畅/工时各半）与通畅优先（通畅 0.7 / 工时 0.3）。 */
enum class WeightScheme(
    val weightOpenness: Double,
    val weightLabor: Double,
    val label: String,
) {
    BALANCED(0.5, 0.5, "均衡"),
    OPENNESS_FIRST(0.7, 0.3, "通畅优先");

    companion object {
        /** 名称反查方案：未知名称回退均衡，保证调用方拿到确定方案。 */
        fun fromName(name: String): WeightScheme {
            return values().firstOrNull { it.name == name } ?: BALANCED
        }
    }
}

/** 待排斗具：编号、通畅度（0–100）、工时（分钟）。 */
data class WeightItem(
    val id: String,
    val openness: Double,
    val laborMin: Double,
)

/** 排序条目：综合分、两线归一化分、贡献占比（0–1）、原始工时。 */
data class WeightEntry(
    val id: String,
    val opennessScore: Double,
    val laborScore: Double,
    val opennessContribution: Double,
    val laborContribution: Double,
    val composite: Double,
    val opennessShare: Double,
    val laborShare: Double,
    val laborMin: Double,
)

/** 拒收记录：条目与拒收原因码，供统计归类，不抛异常。 */
data class WeightRejected(
    val item: WeightItem,
    val reasonCode: Int,
    val reason: String,
)

/** 排序结果：成功条目、拒收条目、所用方案。 */
data class WeightResult(
    val scheme: WeightScheme,
    val entries: List<WeightEntry>,
    val rejected: List<WeightRejected>,
)

const val WEIGHT_CODE_OK = 0
const val WEIGHT_CODE_NON_FINITE = 1
const val WEIGHT_CODE_OPENNESS_OUT = 2
const val WEIGHT_CODE_LABOR_OUT = 3

/** 拒收原因说明表：码 → 文案，统计与提示统一引用。 */
val WEIGHT_REASON_MESSAGES: Map<Int, String> = mapOf(
    WEIGHT_CODE_NON_FINITE to "含非有限值",
    WEIGHT_CODE_OPENNESS_OUT to "通畅度越界",
    WEIGHT_CODE_LABOR_OUT to "工时越界",
)

/** 方案说明表：方案 → 权重配比文案，供对照展示。 */
val WEIGHT_SCHEME_NOTES: Map<WeightScheme, String> = mapOf(
    WeightScheme.BALANCED to "通畅与工时各占一半",
    WeightScheme.OPENNESS_FIRST to "通畅占七成，工时占三成",
)

/** 综合分理论区间：0–100，与两线归一化分同尺度。 */
const val COMPOSITE_MIN = 0.0
const val COMPOSITE_MAX = 100.0

/** 权重和期望：两套方案权重和均应为 1.0，分解占比才可直接归一。 */
const val WEIGHT_SUM_EXPECTED = 1.0

/** 方案权重和：供自检权重配比是否闭合；纯函数不抛异常。 */
fun weightSum(scheme: WeightScheme): Double {
    return scheme.weightOpenness + scheme.weightLabor
}

/** 排序名次起点：第 1 名对应索引 0，对外展示名次需在此基础上 +1。 */
const val RANK_BASE_INDEX = 0

/** 排序结果展示名次偏移：索引 0 对应第 1 名，展示名次 = 索引 + 此偏移。 */
const val RANK_DISPLAY_OFFSET = 1

/** 条目编号是否为空串：空编号会让排序键缺失，校验前先判空。 */
fun hasValidId(item: WeightItem): Boolean {
    return item.id.isNotBlank()
}

/** 工时分段阈值（分钟）：≤60 短工，60–180 常工，>180 长工，仅作批次归类注记。 */
const val LABOR_SHORT_MAX = 60.0
const val LABOR_NORMAL_MAX = 180.0

/**
 * 工时分段代码：1 短工 / 2 常工 / 3 长工；非有限值归 0。
 * 适用条件：工时已通过区间校验；分段只用于统计对照，不参与加权打分。
 */
fun laborBand(laborMin: Double): Int {
    if (!laborMin.isFinite()) return 0
    if (laborMin <= LABOR_SHORT_MAX) return 1
    if (laborMin <= LABOR_NORMAL_MAX) return 2
    return 3
}
