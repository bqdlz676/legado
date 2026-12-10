package io.legado.app.core.host.jadeweight

/**
 * jadeweight 器物重要度模型：铭文字数与纹饰密度双权重合成排序分。
 * 为什么模型层固定两套权重：权重口径属于图谱评级契约，切换方案只换枚举，
 * 不允许在宿主里临时写死系数，保证贡献分解可复核、两套方案可对照。
 */

/** 铭文归一基准字数：达到该字数即记满铭文权重，超出部分不再加分，防长铭垄断排序。 */
const val WEIGHT_CHARS_BASELINE: Int = 100

/** 纹饰密度下限：密度按 0 到 1 登记，低于零视为非法。 */
const val WEIGHT_DENSITY_MIN: Double = 0.0

/** 纹饰密度上限：密度按 0 到 1 登记，高于一视为非法。 */
const val WEIGHT_DENSITY_MAX: Double = 1.0

/** 两套可切权重方案：均衡各半；铭文偏重时铭文占七成、纹饰占三成。 */
enum class WeightScheme(val label: String, val charWeight: Double, val densityWeight: Double) {
    BALANCED("均衡权重", 0.5, 0.5),
    INSCRIPTION_FIRST("铭文偏重", 0.7, 0.3)
}

/** 待评器物：id 用于并列时稳定排序，铭文数与密度为原始登记值。 */
data class WeightItem(
    val id: String,
    val inscriptionChars: Int,
    val ornamentDensity: Double
)

/** 贡献分解：两个分项与合计同时保留，份额为分项占合计比例，合计为零时份额记零。 */
data class WeightContribution(
    val charPart: Double,
    val densityPart: Double,
    val total: Double,
    val charShare: Double,
    val densityShare: Double
)

/** 排序条目：rank 从 1 起编号，条目内同时保留原始器物与分解结果。 */
data class WeightRanked(
    val item: WeightItem,
    val contribution: WeightContribution,
    val rank: Int
)

/** 评级错误码：空列表、非法铭文数、非法密度分别成码，不抛异常。 */
enum class WeightError(val code: String, val message: String) {
    OK("W00", "评级有效"),
    EMPTY_LIST("W01", "待评器物列表为空"),
    ILLEGAL_CHARS("W02", "铭文数为负或缺失"),
    ILLEGAL_DENSITY("W03", "纹饰密度越出零到一区间"),
    BAD_TOPK("W04", "TopK 取值非法，返回空榜")
}

/** 评级结果：全榜与 TopK 同时给出，错误态下两榜均为空列表，对象确定非空。 */
data class WeightResult(
    val scheme: WeightScheme,
    val ranked: List<WeightRanked>,
    val topK: List<WeightRanked>,
    val error: WeightError,
    val note: String
)

/** 评级汇总口径：条目数、均分、最高最低分随方案记录，便于对照两套权重差异。 */
data class WeightStats(
    val itemCount: Int,
    val avgScore: Double,
    val maxScore: Double,
    val minScore: Double,
    val scheme: WeightScheme,
    val decomposed: Boolean
)

/** 榜单分档：按名次把全榜分榜首、中坚、末流三档，供图谱分组展示。 */
enum class RankBand(val label: String) {
    TOP("榜首梯队"),
    MIDDLE("中坚梯队"),
    BOTTOM("末流梯队")
}

/** 榜首梯队占比：全榜前若干名归入榜首，其余对半划入中坚与末流。 */
const val WEIGHT_TOP_RATIO: Double = 0.25

/** 铭文归一说明：达到基准字数即记满铭文权重，超出部分不再加分。 */
const val WEIGHT_CHARS_CAP_NOTE: String = "铭文达基准字数即记满铭文权重"

/** 方案权重对照：返回两套方案的铭文与纹饰系数，供口径复核展示。 */
fun schemeCoefficients(): List<Pair<WeightScheme, Pair<Double, Double>>> {
    return WeightScheme.values().map { it to (it.charWeight to it.densityWeight) }
}
