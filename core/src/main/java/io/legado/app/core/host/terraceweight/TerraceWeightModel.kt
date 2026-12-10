package io.legado.app.core.host.terraceweight

/**
 * 廊庑排序权重模型：按通长与台基层级双权重打分，输出 TopK 与逐条贡献分解。
 * 两套权重方案可切换：规整方案廊长与台基均权偏廊长，崇隆方案向台基层级倾斜。
 */

/** 层级序数上限：五档层级序数取 0–4，超出区间夹持 */
const val TIER_ORDINAL_MAX = 4

/** 默认 TopK：未指定条数时取前三 */
const val DEFAULT_TOP_K = 3

/** 高分档下界：总分不低于零点七归入高分区 */
const val SCORE_HIGH = 0.7
/** 低分档上界：总分低于零点四归入低分区，中间为中分档 */
const val SCORE_LOW = 0.4

/** 权重方案：系数和为 1，两段加权后合成总分 */
enum class WeightScheme(
    val label: String,
    val lengthWeight: Double,
    val tierWeight: Double
) {
    /** 规整·廊庑均权：通长占六成，台基占四成，偏重整体规模 */
    REGULAR("规整·廊庑均权", lengthWeight = 0.6, tierWeight = 0.4),
    /** 崇隆·台基优先：通长占四成，台基占六成，偏重台基高敞 */
    LOFTY("崇隆·台基优先", lengthWeight = 0.4, tierWeight = 0.6)
}

/** 分值分档：按总分归入高、中、低三档，供批次分布统计 */
enum class ScoreBand(val label: String) {
    /** 高分：规模或层级突出 */
    HIGH("高分"),
    /** 中分：形制居中 */
    MID("中分"),
    /** 低分：规模与层级均偏弱 */
    LOW("低分")
}

/**
 * 待排序廊庑条目。
 * @param id 廊庑标识，用于并列时的稳定次序与结果回查
 * @param totalLength 通长（米），来自形制折算结果
 * @param tierOrdinal 台基层级序数：0 素土至 4 须弥座
 */
data class WeightEntry(
    val id: String,
    val totalLength: Double,
    val tierOrdinal: Int
)

/**
 * 打分条目：保留两段贡献分解，便于回溯总分由哪一段撑起。
 * @param id 廊庑标识
 * @param lengthSegment 通长段得分，等于通长权重乘通长归一化值
 * @param tierSegment 台基段得分，等于台基权重乘层级归一化值
 * @param score 总分，两段得分之和
 * @param rank 名次，从 1 起排
 */
data class WeightScored(
    val id: String,
    val lengthSegment: Double,
    val tierSegment: Double,
    val score: Double,
    val rank: Int
)

/**
 * 排序结果。
 * @param items 全量打分条目，按总分降序
 * @param topK 前 K 名切片
 * @param scheme 本次使用的权重方案
 * @param sourceCount 参与排序的条目总数
 */
data class WeightResult(
    val items: List<WeightScored>,
    val topK: List<WeightScored>,
    val scheme: WeightScheme,
    val sourceCount: Int
)

/** 方案对照条目：记录同一批条目在两套方案下的榜首与分差 */
data class SchemeCompare(
    val regularTopId: String,
    val loftyTopId: String,
    val regularTopScore: Double,
    val loftyTopScore: Double,
    val scoreGap: Double
)

/**
 * 条目诊断条目：标注通长或层级字段的清洗原因。
 * @param id 廊庑标识
 * @param issue 人读清洗原因
 */
data class EntryDiagnosis(val id: String, val issue: String)

/** 分值分档分布条目：记录某一档内的条目数量 */
data class ScoreBandCount(val band: ScoreBand, val count: Int)

/**
 * 两段占比条目：单条总分中通长段与台基段的份额。
 * @param id 廊庑标识
 * @param lengthShare 通长段份额，零到一
 * @param tierShare 台基段份额，零到一
 */
data class SegmentShare(val id: String, val lengthShare: Double, val tierShare: Double)

/**
 * 名次条目标签：名次、标识、总分与分值档，供榜单展示使用。
 * @param id 廊庑标识
 * @param rank 名次，从一起
 * @param score 总分
 * @param band 分值档
 */
data class RankSlip(val id: String, val rank: Int, val score: Double, val band: ScoreBand)

/**
 * 批次分差条目：最高分与最低分及极差，反映批次内形制分化程度。
 * @param maxScore 最高分
 * @param minScore 最低分
 * @param spread 极差
 */
data class ScoreSpread(val maxScore: Double, val minScore: Double, val spread: Double)
