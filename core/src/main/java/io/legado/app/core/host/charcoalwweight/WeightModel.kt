package io.legado.app.core.host.charcoalwweight

/**
 * 双权重窑次排序注记：按出炭率与耗柴两个维度给窑次打分排序，
 * 输出 TopK 与逐条贡献分解（出炭段占比、耗柴段占比）。
 */

/** 排序状态码：空批次与非法批次分别给码。 */
object WeightCode {
    /** 排序完成。 */
    const val OK = 0

    /** 无有效窑次可排。 */
    const val ERR_EMPTY = 1

    /** 存在非法批次（负数、NaN），已剔除后再排。 */
    const val ERR_BATCH = 2
}

/**
 * 权重方案：两套可切。
 * @param label 方案名
 * @param wCharcoal 出炭段权重，越高越看重出炭率
 * @param wWood 耗柴段权重，越高越看重低耗柴
 */
enum class WeightScheme(val label: String, val wCharcoal: Double, val wWood: Double) {
    /** 均衡：出炭与耗柴各占一半。 */
    BALANCED("均衡", 0.5, 0.5),

    /** 出炭优先：出炭段七成、耗柴段三成，优先保炭量。 */
    CHARCOAL_FIRST("出炭优先", 0.7, 0.3),
}

/**
 * 窑次记录。
 * @param id 窑次编号
 * @param charcoalKg 本窑出炭量（千克）
 * @param woodKg 本窑耗柴量（千克）
 */
data class KilnBatch(
    val id: String,
    val charcoalKg: Double,
    val woodKg: Double,
)

/**
 * 单条排序结果与贡献分解。
 * @param rank 名次，1 起
 * @param score 综合得分（0–1 区间归一）
 * @param charcoalShare 出炭段贡献占比
 * @param woodShare 耗柴段贡献占比
 * @param rate 出炭率：出炭量 / 耗柴量
 * @param ratio 柴炭比：耗柴量 / 出炭量，越低越省柴
 * @param rateScore 出炭段归一得分
 * @param woodScore 耗柴段归一得分
 */
data class RankEntry(
    val id: String,
    val rank: Int,
    val score: Double,
    val charcoalShare: Double,
    val woodShare: Double,
    val rate: Double,
    val ratio: Double,
    val rateScore: Double,
    val woodScore: Double,
)

/**
 * 排序汇总结果。
 * @param scheme 本次使用的权重方案
 * @param entries 全量排序条目
 * @param topK 前 K 条条目
 * @param total 参与排序的有效窑次数
 * @param status 见 [WeightCode]
 * @param message 判定说明
 */
data class WeightResult(
    val scheme: WeightScheme,
    val entries: List<RankEntry>,
    val topK: List<RankEntry>,
    val total: Int,
    val status: Int,
    val message: String,
)
