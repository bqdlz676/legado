package io.legado.app.core.host.scissorpathweight

/**
 * scissorpathweight 双权重排序：按花样密度与纸张耗用双权重给剪纸花样打分排序，
 * 输出 TopK 与逐条贡献分解（花样段占比、纸张段占比）。
 * 本文件只承载权重方案与数据契约，打分排序在 Host，批次汇总在 Stats。
 */

/** 权重方案：两套可切换；密度段与纸张段权重之和恒为 1，保证分值落在可比区间。 */
enum class WeightScheme(
    // 花样密度段权重：密度越高，成品纹样越饱满。
    val weightDensity: Double,
    // 纸张段权重：纸张耗用越省，利用分越高。
    val weightPaper: Double,
    // 方案中文名，供台账展示当前口径。
    val zh: String
) {
    // 均衡方案：两段各占一半，排序兼顾饱满度与省纸。
    BALANCED(0.5, 0.5, "均衡"),
    // 密度优先方案：密度权重更高，纸张耗用让位于纹样饱满度。
    DENSITY_FIRST(0.7, 0.3, "密度优先");

    companion object {
        // 按名称取方案；未知名回退均衡，保证查表永不落空。
        fun ofName(name: String): WeightScheme {
            return values().firstOrNull { it.zh == name || it.name == name } ?: BALANCED
        }
    }
}

/** 打分区间常量：总分与归一化分值的合法上下界，供 Host 夹值与 Stats 自检对照。 */
object WeightLimit {
    // 分值下界：两段贡献全为零时取到。
    const val SCORE_MIN: Double = 0.0
    // 分值上界：两段贡献全满时取到。
    const val SCORE_MAX: Double = 1.0
}

/** 排序条目：花样密度与纸张耗用原始值；id 用于同分 tiebreak 与结果回写。 */
data class WeightItem(
    // 花样标识；同分时按 id 升序兜底，保证排序结果确定。
    val id: String,
    // 花样密度，归一到 [0,1]；越高纹样越密。
    val density: Double,
    // 纸张耗用面积，平方毫米；耗用越少，纸张利用分越高。
    val paperUseMm2: Double
)

/** 贡献分解：逐条记录两段贡献原值与占比；占比分母为总分，零分条目占比兜底为零。 */
data class WeightContribution(
    // 花样段贡献原值：密度权重 × 归一密度。
    val densityContrib: Double,
    // 纸张段贡献原值：纸张权重 × 纸张利用分。
    val paperContrib: Double,
    // 花样段占比：花样贡献 / 总分；总分零值时兜底 0。
    val densityShare: Double,
    // 纸张段占比：纸张贡献 / 总分；与花样占比互补。
    val paperShare: Double
)

/** 排序后条目：带总分、段分解与名次；rank 从 1 起。 */
data class WeightRanked(
    // 花样标识，与入参 item 对应。
    val id: String,
    // 原始密度留档，便于复核归一过程。
    val density: Double,
    // 原始耗用留档，便于复核纸张利用分。
    val paperUseMm2: Double,
    // 双权重总分，区间 [0,1]。
    val score: Double,
    // 逐条贡献分解。
    val contribution: WeightContribution,
    // 名次，1 为最高；并列时按 tiebreak 规则排定。
    val rank: Int
)

/** 排序看板：记录所用方案、全量排序结果与 TopK 切片；TopK 为全量排序的前缀。 */
data class WeightBoard(
    // 本批次打分采用的权重方案。
    val scheme: WeightScheme,
    // 参与排序的条目总数；空批次为 0。
    val total: Int,
    // 全量排序结果，按总分降序。
    val ranked: List<WeightRanked>,
    // 总分前 K 名切片；K 越界时按可用条数收敛。
    val topK: List<WeightRanked>
)
