package io.legado.app.core.host.siftweight

import kotlin.math.abs

/**
 * 筛次批次入参：筛净率取 0–1 区间小数，耗篾单位克。
 * 适用条件：双权重排序注记；净率越高越好，耗篾越低越好，方向相反需分别归一。
 */
data class SiftBatch(
    val id: String,
    val netRate01: Double,
    val stripCostG: Double
) {
    /** 非数值判定：NaN 直接走错误码，不进入归一化。 */
    fun hasNaN(): Boolean = netRate01.isNaN() || stripCostG.isNaN()

    /** 有限性判定：排除无穷值，避免归一化分母溢出。 */
    fun isFinite(): Boolean = netRate01.isFinite() && stripCostG.isFinite()

    /** 批次等值：供幂等测试复用。 */
    fun sameAs(other: SiftBatch): Boolean =
        id == other.id &&
            abs(netRate01 - other.netRate01) <= 1e-9 &&
            abs(stripCostG - other.stripCostG) <= 1e-9
}

/** 错误码：净率越界、耗篾非法、标识缺失分别落码，不抛异常。 */
enum class SiftErr(val code: Int, val reason: String) {
    OK(0, "批次参数可用"),
    NAN_OR_INFINITE(1, "存在 NaN 或无穷值"),
    NET_RATE_OUT_OF_RANGE(2, "筛净率不在 0–1 区间"),
    COST_NEGATIVE(3, "耗篾为负"),
    EMPTY_ID(4, "批次标识为空")
}

/** 权重方案：均衡方案两参等权；省篾优先方案抬高耗篾权重，压低净率权重。 */
enum class WeightScheme(
    val label: String,
    val netWeight: Double,
    val costWeight: Double,
    val note: String
) {
    BALANCED("均衡", 0.5, 0.5, "净率与耗篾同权，适合常规排产"),
    SAVING_FIRST("省篾优先", 0.35, 0.65, "耗篾权重更高，适合竹料紧缺批次");

    /** 权重和校验：两权之和应为 1，便于方案扩展时自查。 */
    fun weightSum(): Double = netWeight + costWeight
}

/** 单批次得分：归一化分项、综合分与贡献分解并存。 */
data class SiftScore(
    val batch: SiftBatch,
    val netScore: Double,
    val costScore: Double,
    val composite: Double,
    val netShare: Double,
    val costShare: Double,
    val rank: Int
) {
    /** 有效标记：综合分非负且分项在 0–1 内；供上层筛掉归一化越界的脏得分。 */
    val isValid: Boolean
        get() = composite >= 0.0 &&
            netScore in 0.0..1.0 &&
            costScore in 0.0..1.0
}

/** 排序结果：方案、全量得分与 TopK 切片并存，TopK 不复制批次数据。 */
data class SiftRankResult(
    val scheme: WeightScheme,
    val scores: List<SiftScore>,
    val topK: List<SiftScore>
) {
    /** 有效标记：得分非空且名次连续从 1 起编；校验榜单未被截断或错位。 */
    val isValid: Boolean
        get() = scores.isNotEmpty() && scores.firstOrNull()?.rank == 1
}
