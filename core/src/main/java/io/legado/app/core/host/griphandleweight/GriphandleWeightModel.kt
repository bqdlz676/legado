package io.legado.app.core.host.griphandleweight

// 双权重杖品排序模型：同一批杖按“安全承重”与“工时”两套口径加权打分，输出 TopK 与
// 逐条贡献分解（承重段占比、工时段占比），并按总分归入 S/A/B/C 品级。
// 口径约定：工时按成本项处理——工时越短越优（投入少、周转快）；若日后改为“工时代表
// 打磨投入”的正向口径，只需在 Host 归一化处翻转方向，模型结构不动。
// 两套权重方案可切：均衡 0.5/0.5，承重优先 0.7/0.3；权重之和均为 1.0，分数落在 0..1。

/** 待排序条目：id 为杖品编号，safetyLoadN 为安全承重（牛），laborHours 为制作工时（小时）。 */
data class GriphandleWeightItem(
    val id: String,
    val safetyLoadN: Double,
    val laborHours: Double
)

/** 权重方案：label 供注记落档，weightLoad / weightHour 分别为承重段与工时段权重。 */
enum class GriphandleWeightScheme(
    val label: String,
    val weightLoad: Double,
    val weightHour: Double
) {
    // 均衡：两口径各半，用于新品类首批评比，避免单一口径偏置。
    BALANCED("均衡", 0.5, 0.5),
    // 承重优先：承重占七成、工时占三成，用于手杖等承重安全优先的批次。
    LOAD_FIRST("承重优先", 0.7, 0.3)
}

/** 品级档：按总分阈值自上而下归档；阈值与档位在枚举内集中维护，便于按批次口径调整。 */
enum class GriphandleBand(val label: String, val minScore: Double) {
    S("上品", 0.8),
    A("优品", 0.6),
    B("中品", 0.4),
    C("下品", 0.0);

    companion object {
        /** 按分数归档：从高到低找第一个不低于阈值的档；分数为负（异常批次）归 C 档兜底。 */
        fun of(score: Double): GriphandleBand =
            values().lastOrNull { score >= it.minScore } ?: C
    }
}

/** 单条排序结果：score 为加权总分；loadShare / hourShare 为两段在总分中的贡献占比；
 *  bandLabel 为按总分归入的品级档。 */
data class GriphandleWeightEntry(
    val rank: Int,
    val id: String,
    val score: Double,
    val loadShare: Double,
    val hourShare: Double,
    val bandLabel: String,
    val weakFlag: Boolean
)

/** 批次排序输出：code 为 OK 或错误码；topK 为截断后的榜内条目，total 为入批总数。 */
data class GriphandleWeightResult(
    val code: String,
    val scheme: String,
    val topK: List<GriphandleWeightEntry>,
    val total: Int,
    val message: String
)

/** 承重弱线阈值（牛）：安全承重低于此值的条目在榜内单独标记，提示承重余量不足。 */
object GriphandleWeightLimits {
    const val WEAK_LOAD_N = 150.0
}

/** 两套方案比对结果：agreement 为名次一致的条目数，avgRankShift 为平均位次移动，
 *  两个 Top 列表分别记录均衡与承重优先方案的全量名次顺序。 */
data class GriphandleSchemeComparison(
    val agreement: Int,
    val avgRankShift: Double,
    val balancedTop: List<String>,
    val loadFirstTop: List<String>
)

/** 错误码表：与 Host 校验分支一一对应。 */
object GriphandleWeightCodes {
    const val OK = "OK"
    const val ERR_EMPTY = "ERR_EMPTY"
    const val ERR_NAN = "ERR_NAN"
    const val ERR_NON_POSITIVE = "ERR_NON_POSITIVE"
}
