package io.legado.app.core.host.letterfitweight

/**
 * 双权重排序模块：按字框均衡度与金箔用量两套权重对匾品排序，输出 TopK 与贡献分解。
 * 本文件承载权重方案口径、条目与排序结果结构；排序逻辑在 Host，汇总在 Stats。
 */

/** 两套可切换的权重方案：均衡优先与省金优先。 */
enum class WeightScheme {
    /** 均衡优先：看重字框布排均匀，金箔用量次之。 */
    BALANCE_FIRST,

    /** 省金优先：看重节省金箔，均衡度次之。 */
    GOLD_SAVER
}

/** 权重与排序口径集中声明，调整配比只改本对象。 */
object LetterfitWeightSpec {
    /** 均衡优先方案下均衡段权重。 */
    const val BALANCE_FIRST_BALANCE_WEIGHT = 0.70

    /** 均衡优先方案下金箔段权重（金箔越省越好，取用量反向得分）。 */
    const val BALANCE_FIRST_GOLD_WEIGHT = 0.30

    /** 省金优先方案下均衡段权重。 */
    const val GOLD_SAVER_BALANCE_WEIGHT = 0.30

    /** 省金优先方案下金箔段权重。 */
    const val GOLD_SAVER_GOLD_WEIGHT = 0.70

    /** 错误码：排序成功。 */
    const val CODE_OK = 0

    /** 错误码：输入条目列表为空，无匾品可排。 */
    const val CODE_EMPTY_INPUT = 1

    /** 金箔得分下限：用量满分 1 时反向得分为 0。 */
    const val SCORE_FLOOR = 0.0

    /** 金箔得分上限：用量为 0 时反向得分为 1。 */
    const val SCORE_CEIL = 1.0
}

/**
 * 待排序匾品条目。
 * @param id 匾品标识，排序结果原样回传以便回源。
 * @param balance 字框均衡度，0–1，越高越均匀。
 * @param gold 金箔用量系数，0–1，越高越费金。
 */
data class LetterfitWeightItem(
    val id: String,
    val balance: Double,
    val gold: Double
)

/**
 * 单条排序结果：总分、双段贡献占比与名次。
 * 贡献占比为该段加权得分占总分的份额；总分接近零时平分，避免除零。
 */
data class LetterfitWeightRank(
    val id: String,
    val totalScore: Double,
    val balanceShare: Double,
    val goldShare: Double,
    val rank: Int,
    val balance: Double,
    val gold: Double
)

/** 单条得分的分段明细：均衡段加权分、金箔段加权分与合计，供逐条贡献拆解核对。 */
data class ScoreBreakdown(
    val balancePart: Double,
    val goldPart: Double,
    val total: Double
)
