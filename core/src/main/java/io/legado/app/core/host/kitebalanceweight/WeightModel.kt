package io.legado.app.core.host.kitebalanceweight

/**
 * 风筝扎制工艺注记——双权重排序（kitebalanceweight）。
 *
 * 口径：对一批纸鸢，按受风面积与工时两套指标做双权重打分排序，
 * 输出 TopK 与逐条贡献分解（面积段占比、工时段占比）。
 * 两套权重方案可切：均衡、面积优先。非法与空批都返回确定对象，不抛异常、不返回 null。
 */

/**
 * 权重方案。
 * @param label 方案中文名，供工艺注记留痕。
 * @param areaWeight 受风面积权重。
 * @param hourWeight 工时权重。两项权重之和恒为 1。
 */
enum class WeightScheme(
    val label: String,
    val areaWeight: Double,
    val hourWeight: Double
) {
    /** 均衡方案：面积与工时各占一半，不偏科。 */
    BALANCED("均衡", 0.5, 0.5),

    /** 面积优先方案：面积占七成，工时占三成，优先排受风足的风筝。 */
    AREA_FIRST("面积优先", 0.7, 0.3);

    companion object {
        /** 按名称取方案；查无此名回均衡，保证调用方永远拿到确定方案。 */
        fun fromName(name: String): WeightScheme {
            return values().firstOrNull { it.label == name } ?: BALANCED
        }
    }
}

/**
 * 单条纸鸢记录。
 * @param id 纸鸢编号，用于排序并列时的稳定兜底与结果回查。
 * @param areaM2 受风面积（平方米），来自形制推算口径。
 * @param workHours 扎制工时（小时），投入的工序时长。
 */
data class KiteRecord(
    val id: String,
    val areaM2: Double,
    val workHours: Double
)

/**
 * 打分贡献分解。
 * @param areaNorm 面积归一化值（0–1）：本条面积 / 批内最大面积。
 * @param hourNorm 工时归一化值（0–1）：本条工时 / 批内最大工时。
 * @param areaContrib 面积段得分：面积权重 × 面积归一化值。
 * @param hourContrib 工时段得分：工时权重 × 工时归一化值。
 * @param areaShare 面积段占比：面积段得分 / 总分；总分为 0 时记 0。
 * @param hourShare 工时段占比：工时段得分 / 总分；总分为 0 时记 0。
 * @param score 总分：两段得分之和。
 */
data class ScoreBreakdown(
    val areaNorm: Double,
    val hourNorm: Double,
    val areaContrib: Double,
    val hourContrib: Double,
    val areaShare: Double,
    val hourShare: Double,
    val score: Double
) {
    companion object {
        /** 全零分解：批内无有效指标时的兜底，避免占比除零。 */
        fun zero(): ScoreBreakdown = ScoreBreakdown(
            areaNorm = 0.0,
            hourNorm = 0.0,
            areaContrib = 0.0,
            hourContrib = 0.0,
            areaShare = 0.0,
            hourShare = 0.0,
            score = 0.0
        )
    }
}

/**
 * 排序后的单条结果。
 * @param record 原始记录回显。
 * @param breakdown 打分与贡献分解。
 * @param rank 名次，从 1 开始；未上榜的条目名次为 0。
 */
data class RankedEntry(
    val record: KiteRecord,
    val breakdown: ScoreBreakdown,
    val rank: Int
)

/**
 * 一批排序的整体结果。
 * @param scheme 本次使用的权重方案。
 * @param entries 全量排序结果（名次 1 起）。
 * @param topK 前列条目，与 entries 同口径截取。
 * @param total 条目总数。
 */
data class RankResult(
    val scheme: WeightScheme,
    val entries: List<RankedEntry>,
    val topK: List<RankedEntry>,
    val total: Int
) {
    companion object {
        /** 空批兜底：方案记均衡，三个列表为空，总数 0。 */
        fun empty(scheme: WeightScheme): RankResult = RankResult(
            scheme = scheme,
            entries = emptyList(),
            topK = emptyList(),
            total = 0
        )
    }
}
