package io.legado.app.core.host.plumbdropweight

/**
 * 斗具参评条目：编号、可弹线长（m）、耗墨量（ml）。
 * 为什么耗墨量作为越低越好的项参与排序：放线选斗时，线长要长、墨要省，
 * 两项方向相反，宿主里分别归一后再加权，不在条目内混算。
 */
data class PlumbdropweightItem(
    val id: String,
    val paintableLength: Double,
    val inkConsumption: Double
)

/**
 * 两套双权重方案：均衡（线长、耗墨各半）与长线段优先（线长七、耗墨三）。
 * 权重和为 1，保证得分落在归一量纲内；换方案只改这里的系数，排序公式不动。
 */
enum class PlumbdropweightScheme(val lineWeight: Double, val inkWeight: Double, val label: String) {
    BALANCED(0.5, 0.5, "均衡"),
    LINE_PRIORITY(0.7, 0.3, "长线段优先");

    companion object {
        /** 按名取方案；未匹配回均衡方案，避免调用方拿到 null。 */
        fun byName(name: String): PlumbdropweightScheme {
            return values().firstOrNull { it.label == name } ?: BALANCED
        }
    }
}

/**
 * 单条打分结果：总分、线长段占比、耗墨段占比与原始两项量纲。
 * 占比写进结果是为了逐条拆解贡献：排序不只给名次，还能说明这条斗具靠线长还是靠省墨。
 */
data class PlumbdropweightScored(
    val id: String,
    val score: Double,
    val lineShare: Double,
    val inkShare: Double,
    val paintableLength: Double,
    val inkConsumption: Double,
    val schemeLabel: String
)

/**
 * 排序总表：入选 TopK 条目、参评总数、非法条目编号与所用方案。
 * 非法条目单列编号而不是删除留痕，便于复核是哪一只斗具没进排序。
 */
data class PlumbdropweightRanking(
    val top: List<PlumbdropweightScored>,
    val total: Int,
    val invalidIds: List<String>,
    val schemeLabel: String,
    val requestedTopK: Int
)

/**
 * 两条斗具对照结果：胜方编号、负方编号、得分差与所用方案。
 * 并列时胜方负方同记，差值为零；供工序里挑斗具时逐条对照留痕。
 */
data class PlumbdropweightComparison(
    val winnerId: String,
    val loserId: String,
    val margin: Double,
    val schemeLabel: String
)

/**
 * 归一中间行：线长归一值、省墨归一值与原始两项量纲。
 * 单列出来是为了让贡献分解可回溯：先看归一值，再看加权分量，最后看总分。
 */
data class PlumbdropweightNormalized(
    val id: String,
    val normLine: Double,
    val normInkInv: Double,
    val paintableLength: Double,
    val inkConsumption: Double
)

/** 排序口径常量：归一保护下限，防止样本量为零时除零。 */
object PlumbdropweightConst {
    const val ZERO_GUARD = 1e-12
}
