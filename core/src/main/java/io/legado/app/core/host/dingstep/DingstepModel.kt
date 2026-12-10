package io.legado.app.core.host.dingstep

/**
 * dingstep 器用等级模型：按规格分切庶—士—大夫—卿—诸侯五阶。
 * 为什么边界写死在模型层：等级归属是礼制口径，不允许在宿主或汇总层临时改阈值，
 * 模型集中声明边界后，Host 落阶、Stats 计数、测试对照都引用同一份常量。
 */

/** 有效规格分下限：低于零说明录入有误，按非法分处理。 */
const val STEP_MIN_SCORE: Double = 0.0

/** 有效规格分上限：列鼎与纹饰规格登记的最高量程，超出按越界错误码返回。 */
const val STEP_MAX_SCORE: Double = 99.0

/** 庶与士的阶界：等值归上一阶，即恰好 1.0 落士。 */
const val STEP_BOUNDARY_SCHOLAR: Double = 1.0

/** 士与大夫的阶界：恰好 2.0 落大夫。 */
const val STEP_BOUNDARY_MINISTER: Double = 2.0

/** 大夫与卿的阶界：恰好 3.0 落卿。 */
const val STEP_BOUNDARY_NOBLE: Double = 3.0

/** 卿与诸侯的阶界：恰好 4.0 落诸侯。 */
const val STEP_BOUNDARY_LORD: Double = 4.0

/** 近界判定阈值：距阶界小于此值视为近界样本，供复核抽样。 */
const val NEAR_BOUNDARY_GAP: Double = 0.05

/** 五阶枚举：rank 从庶到诸侯递增，label 用于礼器图谱标注。 */
enum class StepTier(val rank: Int, val label: String) {
    COMMONER(0, "庶"),
    SCHOLAR(1, "士"),
    MINISTER(2, "大夫"),
    NOBLE(3, "卿"),
    LORD(4, "诸侯")
}

/** 等级判定错误码：非法分以错误码对象返回，不抛异常。 */
enum class StepError(val code: String, val message: String) {
    OK("S00", "落阶有效"),
    NAN_INPUT("S01", "规格分缺失为 NaN"),
    NEGATIVE("S02", "规格分为负，不成立"),
    OUT_OF_RANGE("S03", "规格分超出登记量程"),
    /** 预留，尚未接线：规格分空缺路径当前未回此码。 */
    EMPTY_SCORE("S04", "规格分空缺")
}

/** 落阶结果：上下界随阶位写死，onBoundary 标记是否正踩阶界，便于复核等值归属。 */
data class StepResult(
    val score: Double,
    val tier: StepTier,
    val lowerBound: Double,
    val upperBound: Double,
    val onBoundary: Boolean,
    val error: StepError,
    val note: String
)

/** 等级汇总口径：分阶计数、平均 rank、踩界次数与非法数分开统计。 */
data class StepStats(
    val total: Int,
    val valid: Int,
    val invalid: Int,
    val byTier: Map<StepTier, Int>,
    val avgRank: Double,
    val boundaryHits: Int
)

/** 阶界表：按 rank 顺序给出闭开区间，下界含、上界不含，等值归属由 Host 统一引用。 */
data class TierRange(val tier: StepTier, val lower: Double, val upper: Double)

/** 构造五阶区间表：诸侯上界取正无穷，表内只放有限下界，避免各阶重复写边界常量。 */
fun tierRanges(): List<TierRange> {
    return listOf(
        TierRange(StepTier.COMMONER, STEP_MIN_SCORE, STEP_BOUNDARY_SCHOLAR),
        TierRange(StepTier.SCHOLAR, STEP_BOUNDARY_SCHOLAR, STEP_BOUNDARY_MINISTER),
        TierRange(StepTier.MINISTER, STEP_BOUNDARY_MINISTER, STEP_BOUNDARY_NOBLE),
        TierRange(StepTier.NOBLE, STEP_BOUNDARY_NOBLE, STEP_BOUNDARY_LORD),
        TierRange(StepTier.LORD, STEP_BOUNDARY_LORD, Double.POSITIVE_INFINITY)
    )
}

/** 阶位礼器参照：每阶对应的典型列鼎数，仅作图谱标注，不参与落阶判定。 */
data class TierReference(val tier: StepTier, val dingCount: Int, val note: String)

/** 列鼎参照表：礼制口径固定写死，不随录入分数浮动，保证图谱注解稳定。 */
fun tierReferences(): List<TierReference> {
    return listOf(
        TierReference(StepTier.COMMONER, 0, "庶民用器不列鼎"),
        TierReference(StepTier.SCHOLAR, 1, "士用一鼎"),
        TierReference(StepTier.MINISTER, 3, "大夫用三鼎"),
        TierReference(StepTier.NOBLE, 5, "卿用五鼎"),
        TierReference(StepTier.LORD, 9, "诸侯用九鼎")
    )
}

/** 阶界是否含下界：当前口径全部含下界，等值归上一阶，集中声明便于复核。 */
fun lowerBoundInclusive(): Boolean {
    return true
}

/** 阶位全称：标签与 rank 拼成完整称谓，供图谱标题使用。 */
fun fullLabel(tier: StepTier): String {
    return "第${tier.rank}阶·${tier.label}"
}

/** 阶界数值表：按 rank 顺序导出四个有限边界，供测试与文档对照。 */
fun boundaryValues(): List<Double> {
    return listOf(
        STEP_BOUNDARY_SCHOLAR,
        STEP_BOUNDARY_MINISTER,
        STEP_BOUNDARY_NOBLE,
        STEP_BOUNDARY_LORD
    )
}
