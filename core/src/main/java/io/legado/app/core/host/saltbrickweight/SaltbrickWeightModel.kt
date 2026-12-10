package io.legado.app.core.host.saltbrickweight

/**
 * 双权重排序模块的数据模型。
 * 为什么双权重：排产既要看出盐量，又要看结晶周期长短；单看出盐会偏好长周期
 * 占池的大池，单看周期会偏好浅池小池，两套方案并列供调度侧切换。
 * 适用条件：同一考察期内的一批盐田，出盐量与周期口径一致；跨季数据不可混排。
 */

// 错误码：0 成功；1 批次为空；2 出盐量或周期为负；4 含 NaN/Inf。
const val RANK_OK = 0
const val RANK_EMPTY = 1
const val RANK_NEGATIVE = 2
const val RANK_NUMERIC = 4

/** 排序权重方案：出盐权重与周期权重之和约定为 1。 */
enum class WeightScheme(
    val label: String,
    val yieldWeight: Double,
    val cycleWeight: Double
) {
    /** 均衡：两段各占一半，适合常规排产。 */
    BALANCED("均衡", 0.5, 0.5),

    /** 出盐优先：出盐占七成、周期占三成，适合抢收季多出盐。 */
    YIELD_FIRST("出盐优先", 0.7, 0.3);

    /** 权重和校验：不等于 1 说明方案配置被改坏，Stats 层据此报警。 */
    fun weightSum(): Double = yieldWeight + cycleWeight
}

/** 待排盐田：id 为田块编号，yieldKg 为考察期累计出盐 kg，cycleDays 为结晶周期日。 */
data class SaltpanYield(
    val id: String,
    val yieldKg: Double,
    val cycleDays: Double
)

/**
 * 排行单行：归一化分、综合分、两段贡献占比；
 * normYield 与 normCycle 都归一到 0–1，综合分为加权和。
 */
data class RankRow(
    val id: String,
    val rawYield: Double,
    val rawCycle: Double,
    val normYield: Double,
    val normCycle: Double,
    val composite: Double,
    val yieldShare: Double,
    val cycleShare: Double,
    val rank: Int
)

/** 排序结果：全量排行 + TopK 切片；错误码非 0 时列表为空对象不抛异常。 */
data class RankResult(
    val scheme: WeightScheme,
    val rows: List<RankRow>,
    val topK: List<RankRow>,
    val errorCode: Int,
    val message: String
)

/** 方案对比条目：两套方案各自榜首与平均综合分，供调度侧看口径差异。 */
data class SchemeCompareRow(
    val scheme: WeightScheme,
    val topId: String,
    val topComposite: Double,
    val avgComposite: Double
)

/** 分段得分视图：综合分拆成出盐段与周期段两个绝对值，便于归因是哪一段撑住排名。 */
data class SegmentScore(
    val yieldSegment: Double,
    val cycleSegment: Double
)

/** 综合分档位：按综合分高低分三档，只做注记不改变权重。 */
enum class ScoreBand(val label: String) {
    STRONG("靠前"),
    MIDDLE("中游"),
    WEAK("偏后")
}

// 综合分档位阈值：≥0.7 靠前，≥0.4 中游，其余偏后；阈值按归一化 0–1 口径划定。
const val BAND_STRONG = 0.7
const val BAND_MIDDLE = 0.4

/** 方案 TopK 交集行：两套方案共同进入 TopK 的田块编号与重合条数。 */
data class SchemeOverlap(
    val commonIds: List<String>,
    val overlapCount: Int
)
