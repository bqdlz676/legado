package io.legado.app.core.host.restangleweight

/**
 * 双权重排序模块的数据模型。
 * 口径：按开片均匀度与釉层厚度双权重给瓷枕打分排序，
 * 输出 TopK 与逐条贡献分解（开片段占比、釉厚段占比）；两套权重方案可切换。
 */

/** 开片均匀度量纲上限（百分制）：超过 100 按 100 截断。 */
const val EVENNESS_MAX = 100.0

/** 釉层厚度量纲上限（毫米）：超过 2.0 按 2.0 截断，厚釉不再加分。 */
const val GLAZE_MAX_MM = 2.0

/** 百分制换算基数：加权总分 0–1 乘此基数得展示用百分制分数。 */
const val SCORE_PERCENT_BASE = 100.0

/** 分数档阈值（百分制）：优档下限。 */
const val SCORE_HIGH = 80.0

/** 良档下限。 */
const val SCORE_GOOD = 60.0

/** 中档下限。 */
const val SCORE_MID = 40.0

/** 权重方案：均衡各半；开片优先把七成权重压在均匀度上。 */
enum class WeightScheme(
    val label: String,
    val description: String,
    val evennessWeight: Double,
    val glazeWeight: Double
) {
    BALANCED("均衡", "均匀度与釉厚各占五成", 0.5, 0.5),
    EVENNESS_FIRST("开片优先", "均匀度占七成，釉厚占三成", 0.7, 0.3)
}

/** 可切换权重方案全集：供方案下拉与核对，新增方案只需补入枚举与本表。 */
val WEIGHT_SCHEMES: List<WeightScheme> = WeightScheme.entries

/** 默认方案：未指定权重时取均衡，避免默认偏向开片或釉厚任一侧。 */
val DEFAULT_SCHEME: WeightScheme = WeightScheme.BALANCED

/** 待排序枕品：id 为标识，evenness 为开片均匀度（0–100），glazeThickness 为釉厚（毫米）。 */
data class PillowScoreItem(
    val id: String,
    val evenness: Double,
    val glazeThickness: Double
)

/**
 * 单条打分结果与贡献分解。
 *
 * @param id 枕品标识
 * @param totalScore 加权总分（0–1）
 * @param scorePercent 百分制展示分（0–100）
 * @param evennessContrib 开片段加权贡献
 * @param glazeContrib 釉厚段加权贡献
 * @param evennessShare 开片段占总分比例
 * @param glazeShare 釉厚段占总分比例
 * @param evennessNorm 归一化后的均匀度（0–1）
 * @param glazeNorm 归一化后的釉厚（0–1）
 * @param rank 名次（从 1 起）
 * @param band 分数档标签（优 / 良 / 中 / 差）
 * @param valid 是否有效
 */
data class ScoreBreakdown(
    val id: String,
    val totalScore: Double,
    val scorePercent: Double,
    val evennessContrib: Double,
    val glazeContrib: Double,
    val evennessShare: Double,
    val glazeShare: Double,
    val evennessNorm: Double,
    val glazeNorm: Double,
    val rank: Int,
    val band: String,
    val valid: Boolean
)
