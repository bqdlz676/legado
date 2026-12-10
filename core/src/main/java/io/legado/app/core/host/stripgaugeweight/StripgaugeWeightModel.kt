package io.legado.app.core.host.stripgaugeweight

/**
 * 双权重排序模块的数据模型（草编席品比选注记）。
 *
 * 适用条件：一批席品各带成席面积与工时，按两套权重方案打分排序；
 * 面积越大越好，工时越短越好。归一化在批次内部做，跨批次不可比。
 */
object StripgaugeWeightConst {

    /** 错误码：成功。 */
    const val CODE_OK = 300

    /** 错误码：条目全部非法。 */
    const val CODE_ALL_INVALID = 301

    /** 错误码：批次为空。 */
    const val CODE_EMPTY = 302

    /** 单件样本或同值样本归一化时取中性占比 0.5，避免除零。 */
    const val NEUTRAL_SHARE = 0.5
}

/** 待排序席品：面积（平方厘米）与工时（分钟）。 */
data class GaugeEntry(
    val id: String,
    val name: String,
    val areaCm2: Double,
    val workMinutes: Double
)

/** 权重方案：areaWeight 配面积段，timeWeight 配工时段，两数之和为 1。 */
enum class WeightScheme(
    val areaWeight: Double,
    val timeWeight: Double,
    val label: String
) {
    BALANCED(0.5, 0.5, "均衡"),
    AREA_FIRST(0.7, 0.3, "面积优先");

    /** 权重和自检口径：两套方案都按和为 1 设计。 */
    fun weightSum(): Double = areaWeight + timeWeight
}

/**
 * 单条排序条目。
 *
 * @param areaShare 面积段归一占比 0..1，越大越好。
 * @param timeShare 工时段归一占比 0..1，工时越短占比越高。
 * @param areaContrib 加权后面积贡献 = 面积权重 × 面积占比。
 * @param timeContrib 加权后工时贡献 = 工时权重 × 工时占比。
 * @param totalScore 两项贡献之和，排序主键。
 */
data class RankEntry(
    val rank: Int,
    val id: String,
    val name: String,
    val areaShare: Double,
    val timeShare: Double,
    val areaContrib: Double,
    val timeContrib: Double,
    val totalScore: Double
)

/** 排序结果：全量条目与 TopK 切片，非法条数单独计数。 */
data class GaugeResult(
    val code: Int,
    val message: String,
    val scheme: WeightScheme,
    val entries: List<RankEntry>,
    val topK: List<RankEntry>,
    val validCount: Int,
    val invalidCount: Int
)

/** 贡献分解条目：占比与加权贡献成对保留，便于逐条复核。 */
data class ContributionSplit(
    val areaShare: Double,
    val timeShare: Double,
    val areaContrib: Double,
    val timeContrib: Double
)

/** 排名档位：按总分划金、银、铜，用于陈列分组。 */
enum class RankTier(val label: String) {
    GOLD("金"),
    SILVER("银"),
    BRONZE("铜");

    companion object {
        /** 金银分界：总分 ≥ 0.6 记金。 */
        const val GOLD_SCORE = 0.6

        /** 银铜分界：总分 ≥ 0.35 记银，其余记铜。 */
        const val SILVER_SCORE = 0.35

        /** 按总分落档；阈值取两套权重下都能拉开的位置，避免全挤在一档。 */
        fun tierOf(totalScore: Double): RankTier = when {
            totalScore >= GOLD_SCORE -> GOLD
            totalScore >= SILVER_SCORE -> SILVER
            else -> BRONZE
        }
    }
}
