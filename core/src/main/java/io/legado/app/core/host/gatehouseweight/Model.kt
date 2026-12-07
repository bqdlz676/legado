package io.legado.app.core.host.gatehouseweight

/**
 * 双权重排序（gatehouseweight）模型层。
 * 排序由两段加权合成：围合面积段 + 防御层级段；两套权重方案可切换。
 * 权重、错误码、条目与排名形状集中在此，Host 负责归一化与排序，Stats 负责汇总派生。
 * 适用条件：纯数据结构，不依赖平台 API。
 */

/** 权重方案：均衡与防御优先两套，权重值写死在枚举项里。 */
enum class WeightScheme(
    /** 面积段权重。 */
    val areaWeight: Double,
    /** 防御段权重。 */
    val defenseWeight: Double,
    /** 方案中文说明。 */
    val description: String,
) {
    /** 均衡方案：面积与防御各占一半，适合综合选屋。 */
    BALANCED(0.5, 0.5, "面积与防御等权"),

    /** 防御优先方案：防御占七成，面积占三成，适合安防导向排序。 */
    DEFENSE_FIRST(0.3, 0.7, "防御优先，防御段占七成");

    /** 权重和是否为 1：自检口径，防止权重配错导致分数漂移。 */
    fun weightsSum(): Double = areaWeight + defenseWeight
}

/** 排序口径常量。 */
object WeightSpec {
    /** 默认 TopK：未指定时取前若干条，避免一次返回全量。 */
    const val DEFAULT_TOP_K = 10
    /** 防御层级上限：与防御阶口径一致，用于防御段归一化分母。 */
    const val MAX_TIER = 4
    /** 面积下限：低于此值按 0 处理，避免极小值放大归一化误差。 */
    const val AREA_FLOOR = 0.0
}

/** 排序错误码；0 成功，非零为口径异常。 */
object WeightCode {
    /** 排序成功。 */
    const val OK = 0
    /** 条目列表为空：空态兜底，返回空排名而不是抛异常。 */
    const val EMPTY_ENTRIES = 1
    /** 权重方案权重和不为 1：配置自检失败。 */
    const val WEIGHT_MISMATCH = 2
}

/** 待排序围屋条目：面积（平方米）与防御层级（0–4）。 */
data class HouseEntry(
    val id: String,
    val area: Double,
    val tier: Int,
)

/** 单条排名结果：含归一化值、两段贡献与占比分解。 */
data class RankedEntry(
    val rank: Int,
    val id: String,
    /** 合成总分，取值 0–1。 */
    val score: Double,
    /** 面积段归一化值，0–1。 */
    val areaNorm: Double,
    /** 防御段归一化值，0–1。 */
    val defenseNorm: Double,
    /** 面积段加权贡献：面积权重 × 面积归一化。 */
    val areaContribution: Double,
    /** 防御段加权贡献：防御权重 × 防御归一化。 */
    val defenseContribution: Double,
    /** 面积段占总分比例；总分 0 时记 0。 */
    val areaShare: Double,
    /** 防御段占总分比例；总分 0 时记 0。 */
    val defenseShare: Double,
)

/** 排序报告：全量排名、TopK 切片与汇总口径。 */
data class WeightReport(
    val ok: Boolean,
    val code: Int,
    val message: String,
    val scheme: WeightScheme,
    val entries: List<RankedEntry>,
    val topK: List<RankedEntry>,
    val requestedTopK: Int,
)

/** 单条目录入审计：id 是否为空、面积是否合法、阶位是否越界，供清洗前回查。 */
data class EntryAudit(
    val id: String,
    val idBlank: Boolean,
    val areaValid: Boolean,
    val tierInRange: Boolean,
    val note: String,
)

/** 两套方案对照结果：同一条目在均衡与防御优先下的分数与名次差。 */
data class SchemeComparison(
    val id: String,
    val balancedScore: Double,
    val defenseFirstScore: Double,
    /** 防御优先名次减均衡名次：负为防御方案下排名上升。 */
    val rankDelta: Int,
)
