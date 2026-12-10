package io.legado.app.core.host.resistfoldweight

/**
 * 双权重排序模块（resistfoldweight）：按上染深度与耗靛两条线给批次打分排序。
 * 深度越高越好；耗靛越低越好，故耗靛先归一化再取反，作为省靛效率参与得分。
 */

/** 权重方案：两套可切换；权重之和恒为 1，保证得分口径可比 */
enum class WeightScheme(val label: String, val depthWeight: Double, val consWeight: Double) {
    /** 均衡：深度与省靛各占一半，适合日常排产 */
    BALANCED("均衡", 0.5, 0.5),

    /** 深染优先：深度占七成五，省靛占两成五，适合赶深色单 */
    DEPTH_FIRST("深染优先", 0.75, 0.25)
}

/** 批次入参：id 为批次号，depth 为上染深度 0..1，indigo 为耗靛量（相对值） */
data class DyeBatch(
    val id: String,
    val depth: Double,
    val indigo: Double
)

/** 排序结果条目：share 为该条目得分里两条线的占比，便于逐条分解贡献 */
data class RankedBatch(
    val rank: Int,
    val id: String,
    val score: Double,
    val depthShare: Double,
    val consShare: Double,
    val valid: Boolean
)

/** 排序总结果：ranked 为截取 TopK 后的有序条目，dropped 为被判非法剔除的条数 */
data class RankResult(
    val scheme: WeightScheme,
    val ranked: List<RankedBatch>,
    val dropped: Int
)

/** 打分口径常量：归一化区间退化时的中位取值，避免全部同值时得分塌成 0 */
const val FLAT_NORM = 0.5

/** 排序错误不抛异常；非法批次只标 valid=false 并计入 dropped */
object RankCode {
    /** 条目合法 */
    const val VALID = 0
    /** 深度或耗靛为负 */
    const val NEGATIVE = 3
    /** 条目含 NaN 或无穷 */
    const val DIRTY_FLOAT = 4
}

/** 得分下限保护：归一化失效时得分不低于 0，不出现负分 */
const val SCORE_FLOOR = 0.0

/** 条目打分明细：两条线归一化值、分量与最终分，便于逐条复盘贡献 */
data class BatchScore(
    val depthNorm: Double,
    val consNorm: Double,
    val efficiency: Double,
    val depthPart: Double,
    val consPart: Double,
    val score: Double
)

/** 方案说明查表集：台账展示用，口径与枚举权重一致 */
object WeightTable {

    /** 方案说明：两套方案各自适用场景，批注栏直接取用 */
    fun description(scheme: WeightScheme): String = when (scheme) {
        WeightScheme.BALANCED -> "深度与省靛各半，日常排产"
        WeightScheme.DEPTH_FIRST -> "深度优先，赶深色单"
    }

    /** 全部方案清单：方案切换下拉用，顺序即枚举顺序 */
    fun all(): List<WeightScheme> = WeightScheme.values().toList()
}

/** 归一化下界：深度与效率最低档取值 */
const val NORM_FLOOR = 0.0

/** 归一化上界：深度与效率最高档取值 */
const val NORM_CEIL = 1.0

/** 榜首回退编号：空列表榜首占位，避免空串在台账上产生歧义 */
const val FALLBACK_TOP_ID = "-"

/** 排序概览：方案名、榜首编号、参与条数与剔除数，供卡片头部展示 */
data class RankOverview(
    val schemeLabel: String,
    val topId: String,
    val rankedCount: Int,
    val dropped: Int
)
