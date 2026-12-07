package io.legado.app.core.host.tilemoldweight

/**
 * 窑位双权重排序的数据模型（窑具注记）。
 * 适用条件：候选窑位含堆叠层数与成品率两项；成品率为 [0,1]，层数为非负整数。
 * 两套权重方案可切换：均衡方案层数与成品率各半；重产量方案侧重层数。
 */

/**
 * 候选窑位。
 * @param id 窑位标识，用于回查与并列排序；@param tierCount 堆叠层数；@param yieldRate 成品率 0–1。
 */
data class KilnSlot(
    val id: String,
    val tierCount: Int,
    val yieldRate: Double
)

/**
 * 剔除原因枚举：记录非法候选为何不进榜单，便于批次复核，而不是笼统计数。
 */
enum class ExcludeReason(val code: String, val label: String) {
    /** 层数为负。 */
    NEG_TIER("neg-tier", "层数为负"),

    /** 成品率非有限值（NaN 或无穷大）。 */
    BAD_YIELD("bad-yield", "成品率非有限"),

    /** 成品率越出 [0,1]。 */
    YIELD_RANGE("yield-range", "成品率越界"),

    /** 标识为空。 */
    BLANK_ID("blank-id", "窑位标识为空")
}

/**
 * 权重方案。
 * @param code 机器可读标识；@param label 中文方案名；@param wTier 层数权重；@param wYield 成品率权重。
 * 两项权重之和为 1，保证总分落在与单项可比的量纲内。
 */
enum class WeightScheme(
    val code: String,
    val label: String,
    val wTier: Double,
    val wYield: Double
) {
    /** 均衡：层数与成品率各占一半，适于两项都要顾的日常排窑。 */
    BALANCED("balanced", "均衡", 0.5, 0.5),

    /** 重产量：层数占七成、成品率占三成，适于窑位富余、优先追装烧量的批次。 */
    OUTPUT_FIRST("output", "重产量", 0.7, 0.3);

    companion object {
        /** 按 code 反查方案；查不到返回 null，由调用方兜底为均衡方案。 */
        fun byCode(code: String): WeightScheme? = entries.firstOrNull { it.code == code }
    }

    /** 权重和：恒为 1；保留方法供口径校验，防止后续改权值时破坏量纲。 */
    fun weightSum(): Double = wTier + wYield
}

/**
 * 单窑位得分与贡献分解。
 * @param id 窑位标识；@param tierSegment 层数段得分；@param yieldSegment 成品率段得分。
 * @param total 两段之和；@param rank 名次，从 1 起；非法候选不进入本列表。
 * @param tierShare 层数段占总分比例；总分零时记零；@param band 名次档位注记。
 */
data class SlotScore(
    val id: String,
    val tierSegment: Double,
    val yieldSegment: Double,
    val total: Double,
    val rank: Int,
    val tierShare: Double,
    val band: String
)

/**
 * 名次档位标签：与 Host 分档口径一致，集中定义避免标签字符串散落。
 */
object RankBand {
    /** 第一名。 */
    const val TOP: String = "榜首"

    /** 前三成。 */
    const val MID_UP: String = "中上"

    /** 三至七成。 */
    const val MIDDLE: String = "中段"

    /** 后三成。 */
    const val LOW: String = "靠后"
}

/**
 * 排序结果。
 * @param scheme 使用的方案 code；@param topK 前 K 名；@param all 全部合法候选按名次排列。
 * @param excluded 因非法被剔除的候选条数；@param excludedByReason 剔除原因到条数。
 */
data class RankResult(
    val scheme: String,
    val topK: List<SlotScore>,
    val all: List<SlotScore>,
    val excluded: Int,
    val excludedByReason: Map<ExcludeReason, Int>
)
