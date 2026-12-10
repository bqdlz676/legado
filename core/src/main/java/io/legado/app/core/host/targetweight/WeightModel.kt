package io.legado.app.core.host.targetweight

/**
 * 射手双权重排序的数据契约（weight 包）。
 * 口径：张力与命中环数两套权重可切；输出 TopK 与每项贡献分解。
 */

/**
 * 权重方案。两套权重互补，系数之和恒为 1，保证总分落在 0.0–1.0 区间可比。
 */
enum class WeightScheme(
    /** 张力权重 */
    val tensionWeight: Double,
    /** 环数权重 */
    val ringWeight: Double,
    val label: String
) {
    /** 张力优先：弓力重，环数轻 */
    TENSION_FORWARD(0.7, 0.3, "张力优先"),

    /** 环数优先：射艺准，弓力轻 */
    RING_FORWARD(0.3, 0.7, "环数优先");

    /** 权重和自检用：两套方案都必须配平到 1.0 */
    fun weightSum(): Double = tensionWeight + ringWeight

    /** 方案注记：台账行内写明两套系数，避免只看名次不解口径 */
    fun describe(): String = "$label（张力 $tensionWeight / 环数 $ringWeight）"
}

/**
 * 射手记录。
 * @param id 稳定标识，平分时按 id 升序兜底，保证排序可复现
 * @param name 姓名注记
 * @param tensionKgf 所用弓张力，千克力；非法负值在执行层兜为 0
 * @param ringScore 命中环数，0–10；越界在执行层夹回区间
 */
data class Shooter(
    val id: String,
    val name: String,
    val tensionKgf: Double,
    val ringScore: Int
)

/**
 * 单项排序条目。
 * @param rank 名次，从 1 起；平分按 id 兜底后仍占独立名次
 * @param shooter 原射手记录
 * @param totalScore 合成总分，权重加权后的归一值
 * @param tensionShare 张力贡献分量，未加环数项前的张力分项
 * @param ringShare 环数贡献分量
 */
data class WeightEntry(
    val rank: Int,
    val shooter: Shooter,
    val totalScore: Double,
    val tensionShare: Double,
    val ringShare: Double
)

/**
 * 一批排序结果。
 * @param entries 排序后的条目，长度不超过 TopK
 * @param scheme 本次采用的权重方案
 * @param requestedTopK 请求的 K 值；≤0 表示取全部
 * @param cohortSize 入册射手总数（截断前）
 */
data class RankingResult(
    val entries: List<WeightEntry>,
    val scheme: WeightScheme,
    val requestedTopK: Int,
    val cohortSize: Int
)

/**
 * 分量分解对照。同一射手在两套方案下的名次与总分，供换权重前后复盘谁上浮谁回落。
 * @param shooterId 射手稳定标识
 * @param tensionRank 张力优先方案名次；未入册记 -1
 * @param ringRank 环数优先方案名次；未入册记 -1
 * @param tensionScore 张力优先方案总分
 * @param ringScore 环数优先方案总分
 */
data class SchemeFaceoffRow(
    val shooterId: String,
    val tensionRank: Int,
    val ringRank: Int,
    val tensionScore: Double,
    val ringScore: Double
)

/**
 * 排序常量与合法区间。集中放置便于调口径时一处修改。
 */
object WeightSpec {

    /** 环数下限 */
    const val RING_MIN = 0

    /** 环数上限 */
    const val RING_MAX = 10

    /** 环数归一除数：满环 10 折算到 0.0–1.0 */
    const val RING_DIVISOR = 10.0

    /** 总分合法下界：归一加权后不应为负 */
    const val SCORE_MIN = 0.0

    /** 总分合法上界：权重和为 1，归一值不超 1.0 */
    const val SCORE_MAX = 1.0
}
