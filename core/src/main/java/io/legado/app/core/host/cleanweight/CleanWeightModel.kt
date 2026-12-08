package io.legado.app.core.host.cleanweight

/**
 * 双权重排序注记：箕次清杂率与耗篾的加权评分模型。
 * 口径：清杂率越高越好，耗篾越低越好；纯计算，不接平台依赖。
 */

/** 单个箕次：id 标识，cleanliness 清杂率（0–1），stripCost 耗篾（相对值，越低越省）。 */
data class CleanItem(
    val id: String,
    val cleanliness: Double,
    val stripCost: Double
)

/**
 * 权重方案。
 * cleanWeight 作用于清杂段，costWeight 作用于耗篾段（反向）；两者之和不必为 1，
 * 贡献分解占比时再按段和归一，故方案间可直接比较分值结构。
 */
data class WeightScheme(
    val name: String,
    val cleanWeight: Double,
    val costWeight: Double
)

/** 评分行：总分、两段实得分与两段占比，rank 为排序后名次（从 1 起）。 */
data class ScoreRow(
    val id: String,
    val rank: Int,
    val score: Double,
    val cleanPart: Double,
    val costPart: Double,
    val cleanShare: Double,
    val costShare: Double
)

/** 排序结果：所用方案、全量评分行、TopK 行、错误码。 */
data class WeightRanking(
    val schemeName: String,
    val rows: List<ScoreRow>,
    val topK: List<ScoreRow>,
    val code: Int
)

/**
 * 评分明细：两段归一前的原值与实得分拆开留存，
 * 便于事后复盘某项是清杂占优还是省篾占优，不只看总分。
 */
data class ScoreDetail(
    val id: String,
    val cleanNorm: Double,
    val costNorm: Double,
    val cleanPart: Double,
    val costPart: Double
)

/** 单条样本问题记录：id 与问题描述，供清单清洗逐项核对。 */
data class ItemIssue(
    val id: String,
    val reason: String
)

/** 两套方案的前列差异：TopK 各自名单与仅在单方案上榜的 id。 */
data class SchemeDrift(
    val firstScheme: String,
    val secondScheme: String,
    val firstTop: List<String>,
    val secondTop: List<String>,
    val onlyInFirst: List<String>,
    val onlyInSecond: List<String>
)

/** 评分档位：按总分落优/中/差三档，阈值随方案分值区间取经验值。 */
enum class ScoreBand(val label: String) {
    EXCELLENT("优"),
    FAIR("中"),
    POOR("差")
}

// 错误码：0 合格；301 空箕次清单；302 含非法数值。
const val WEIGHT_OK = 0
const val WEIGHT_ERR_EMPTY = 301
const val WEIGHT_ERR_BAD_VALUE = 302

object WeightSchemeCatalog {
    // 均衡方案：清杂与省篾各占一半，适合日常比价。
    val BALANCE = WeightScheme("均衡", 0.5, 0.5)

    // 省篾优先方案：压低耗篾权重倾向更强，清杂只守底线；适合篾料紧张的批次。
    val STRIP_FIRST = WeightScheme("省篾优先", 0.35, 0.65)

    /** 按名取方案：查不到回退均衡，保证调用方永远拿到确定方案对象。 */
    fun byName(name: String): WeightScheme = when (name) {
        STRIP_FIRST.name -> STRIP_FIRST
        else -> BALANCE
    }
}
