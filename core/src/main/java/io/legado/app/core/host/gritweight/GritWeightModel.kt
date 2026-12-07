package io.legado.app.core.host.gritweight

/**
 * 双权重排序口径：按磨粉率与耗石两项指标给磨次排序。
 *
 * 磨粉率越高越好，耗石越低越好。两项先各自归一化到 0–1，再按方案权重加权求和。
 * 两套方案可切：均衡（两项各半）与省石优先（加重耗石权重）。
 * 每条结果保留磨粉段占比、耗石段占比与两段加权贡献，便于逐条分解得分来源。
 */

/** 排序错误码：0 正常；空记录、非有限值、负值、非法 K 分别命名。 */
object WeightError {
    const val OK = 0
    const val ERR_EMPTY = 1
    const val ERR_NON_FINITE = 2
    const val ERR_NEGATIVE = 3
    const val ERR_INVALID_K = 4
}

/** 归一化防护常量：最大值不大于此阈值时视为无样本，避免除以零。 */
object WeightGuard {
    /** 高优指标全零时占比兜底值。 */
    const val HIGH_ZERO_FALLBACK = 0.0

    /** 低优指标全零时占比兜底值（视为无耗石）。 */
    const val LOW_ZERO_FALLBACK = 1.0
}

/**
 * 权重方案。
 *
 * @param label 方案中文名。
 * @param rateWeight 磨粉段权重。
 * @param stoneWeight 耗石段权重；两段权重之和为 1，加权后得分仍落在 0–1。
 * @param description 方案适用场景注记。
 */
enum class WeightScheme(
    val label: String,
    val rateWeight: Double,
    val stoneWeight: Double,
    val description: String
) {
    /** 均衡方案：磨粉与耗石各占一半，适合常规选型对照。 */
    BALANCED("均衡", 0.5, 0.5, "磨粉与耗石等权，适合常规磨次对照选型"),

    /** 省石优先方案：耗石权重更高，适合石料紧缺、优先省料的场景。 */
    STONE_FIRST("省石优先", 0.35, 0.65, "加重耗石权重，适合石料紧缺优先省料");

    /** 权重和自检口径：两段权重应互补为 1，供注记核对。 */
    fun weightSum(): Double = rateWeight + stoneWeight

    companion object {
        /** 按名称取方案；未匹配返回 null，调用方不得假设一定命中。 */
        fun byName(name: String): WeightScheme? = entries.firstOrNull { it.label == name }
    }
}

/** 单条磨次记录：磨粉率 kg/h、耗石 kg；id 用于稳定排序与结果回指。 */
data class GrindRecord(
    val id: String,
    val powderRateKgPerH: Double,
    val stoneCostKg: Double
)

/**
 * 单条得分分解。
 *
 * @param ratePart 磨粉段归一化占比 0–1。
 * @param stonePart 耗石段归一化占比 0–1（耗石越低占比越高）。
 * @param rateContribution 磨粉段加权贡献 = 磨粉权重 × 磨粉段占比。
 * @param stoneContribution 耗石段加权贡献 = 耗石权重 × 耗石段占比。
 * @param score 加权总分 0–1，等于两段贡献之和。
 * @param rank 名次，1 起；并列时按 id 字典序稳定排序。
 */
data class ScoreEntry(
    val id: String,
    val ratePart: Double,
    val stonePart: Double,
    val rateContribution: Double,
    val stoneContribution: Double,
    val score: Double,
    val rank: Int
)

/**
 * 排序结果。
 *
 * entries 为全量排序后的条目；topK 为前 K 条切片。
 * code 非 0 时两列表均为空，message 写明原因，不抛异常。
 */
data class RankResult(
    val code: Int,
    val scheme: WeightScheme,
    val entries: List<ScoreEntry>,
    val topK: List<ScoreEntry>,
    val message: String
)

/** 方案对比注记：两套方案在同一批记录上的名次差异供选型参考。 */
data class SchemeComparison(
    val balanced: RankResult,
    val stoneFirst: RankResult
)

/** 名次快照：只保留 id 顺序，便于做方案间名次对照与幂等核对。 */
data class RankIdSnapshot(
    val ids: List<String>,
    val topIds: List<String>
)
