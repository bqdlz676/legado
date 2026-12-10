package io.legado.app.core.host.buoyancyweight

/**
 * 双权重排序模型（buoyancyweight）。
 *
 * 口径：筏次按“浮载比”（每根竹杆承载的载重，越高越好）与“耗竹”（用竹根数，越少越好）
 * 两套指标加权合成排序；输出 TopK 与逐条贡献分解（浮载段占比、耗竹段占比）。
 * 权重方案可在均衡与省竹优先之间切换。本包只做竹筏扎制工艺注记。
 */

/** 待排序筏次条目：编号、用竹根数、额定载重（千克）、排长、排宽（后两项留作复核口径）。 */
data class BuoyancyWeightItem(
    val id: String,
    val poleCount: Int,
    val ratedLoadKg: Double,
    val lengthM: Double,
    val widthM: Double,
)

/**
 * 权重方案。
 *
 * buoyancyWeight：浮载比权重；costWeight：耗竹权重。两套权重之和均为 1，
 * 保证合成分数落在 0–1 区间，不同方案的分差可直接对照。
 */
enum class WeightScheme(val buoyancyWeight: Double, val costWeight: Double, val label: String) {
    BALANCED(0.5, 0.5, "均衡"),
    BAMBOO_SAVING(0.3, 0.7, "省竹优先");

    companion object {
        /** 按名称取方案；未知名回落到均衡，避免外部脏字符串导致空指针。 */
        fun fromName(name: String?): WeightScheme =
            values().firstOrNull { it.name.equals(name, ignoreCase = true) } ?: BALANCED
    }
}

/**
 * 单条筏次的打分与贡献分解。
 *
 * buoyScore / costScore 为队列内 min-max 归一后的 0–1 分；
 * composite 为加权合成总分；buoyShare / costShare 为两段在合成分内的占比（0–1）。
 */
data class BuoyancyWeightScore(
    val item: BuoyancyWeightItem,
    val buoyRatio: Double,
    val buoyScore: Double,
    val costScore: Double,
    val composite: Double,
    val buoyShare: Double,
    val costShare: Double,
    val rank: Int,
)

/** 归一方式：min-max 按数值跨度拉满 0–1；rank 按名次折算，抗极端值拉偏。 */
enum class NormalizeMode(val label: String) {
    MIN_MAX("跨度归一"),
    RANK("名次归一");
}

/** 排序结果；空队列或全非法时返回确定对象，错误码说明原因，不抛异常。 */
data class BuoyancyWeightRankResult(
    val scheme: WeightScheme,
    val topK: List<BuoyancyWeightScore>,
    val all: List<BuoyancyWeightScore>,
    val errorCode: Int,
    val message: String,
) {
    companion object {
        const val CODE_OK: Int = 0
        const val CODE_EMPTY: Int = 1
        const val CODE_INVALID_ITEM: Int = 2

        /** 合法排序结果。 */
        fun ok(scheme: WeightScheme, topK: List<BuoyancyWeightScore>, all: List<BuoyancyWeightScore>): BuoyancyWeightRankResult =
            BuoyancyWeightRankResult(scheme, topK, all, CODE_OK, "排序完成")

        /** 非法兜底：队列空或条目非法，榜单留空。 */
        fun fail(scheme: WeightScheme, code: Int, message: String): BuoyancyWeightRankResult =
            BuoyancyWeightRankResult(scheme, emptyList(), emptyList(), code, message)
    }
}
