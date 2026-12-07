package io.legado.app.core.host.ashglazeweight

// 双权重排序（weight）：按呈色深度与成色率两个维度给釉样打分排序，输出 TopK 与逐条贡献分解。
// 为什么拆两套权重方案：选样视角不同——评标样看重发色均衡（均衡方案），
// 配量产线看重发色优先（呈色优先方案）；权重显式枚举，切换不改打分公式。
// 适用条件：深度 0–100、成色率 0–1；非法样剔除出排序但计入 invalidCount，留档可查。

/** 釉样原始记录。sampleId 为样片编号，深度与成色率为实测值。 */
data class AshGlazeWeightSample(
    val sampleId: String,
    val colorDepth: Double,
    val yieldRate: Double
)

/** 权重方案：BALANCED 两维各半；COLOR_FIRST 呈色占 0.7、成色占 0.3。 */
enum class WeightScheme(
    val colorWeight: Double,
    val yieldWeight: Double,
    val label: String
) {
    BALANCED(0.50, 0.50, "均衡"),
    COLOR_FIRST(0.70, 0.30, "呈色优先")
}

/**
 * 单样打分明细。
 * totalScore 加权总分 0–1；colorShare / yieldShare 为该样总分里两段贡献占比，二者之和为 1。
 * rank 从 1 起；invalid 样不进入名次，排名字段保留 0。
 */
data class AshGlazeWeightScore(
    val sampleId: String,
    val totalScore: Double,
    val colorShare: Double,
    val yieldShare: Double,
    val rank: Int
)

/** 排序报告：所用方案、全量打分明细、TopK 切片、被剔除的非法样计数。 */
data class AshGlazeWeightReport(
    val scheme: WeightScheme,
    val scores: List<AshGlazeWeightScore>,
    val topK: List<AshGlazeWeightScore>,
    val invalidCount: Int
)

/** 样片评级：按加权总分落 A / B / C / D 四档，阈值闭区间，供选样分级展示。 */
enum class AshGlazeGrade(val label: String, val lowerBound: Double) {
    A("优选", 0.75),
    B("可用", 0.50),
    C("备选", 0.30),
    D("淘汰", 0.0)
}

/** 同一样片在两套方案下的名次对照：名次差为名次绝对值之差，越大说明口径分歧越明显。 */
data class AshGlazeRankDiff(
    val sampleId: String,
    val balancedRank: Int,
    val colorFirstRank: Int,
    val rankDrift: Int
)

/** 量纲边界集中处：深度 0–100，成色率 0–1；越界或 NaN 视为非法样。 */
object AshGlazeWeightBounds {
    const val DEPTH_MIN = 0.0
    const val DEPTH_MAX = 100.0
    const val YIELD_MIN = 0.0
    const val YIELD_MAX = 1.0
}
