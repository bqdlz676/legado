package io.legado.app.core.host.ringpitchweight

import kotlin.math.isNaN

/**
 * 双权重碗品排序注记（ringpitchweight）。
 * 按扣击音高与壁厚一致性两个维度给每件碗打分，加权汇总后输出 TopK，并逐条分解两项贡献占比。
 * 适用条件：音高单位赫兹，壁厚为同一碗多点实测毫米列表；样本在打分前先做有效性过滤，非法样本不进入排序。
 */

/** 待评样本：编号、扣击音高、壁厚实测列表。 */
data class RingpitchSample(
    val id: String,
    val pitchHz: Double,
    val wallThicknessMm: List<Double>
)

/** 权重方案：两套可切换；权重之和恒为 1，保证总分落在 0–1 区间。 */
enum class WeightScheme(
    val label: String,
    val pitchWeight: Double,
    val consistencyWeight: Double
) {
    /** 均衡：音高与壁厚一致性各占一半。 */
    BALANCED("均衡", 0.5, 0.5),

    /** 音色优先：音高占七成，一致性占三成，偏向听感清脆的碗。 */
    TIMBRE_FIRST("音色优先", 0.7, 0.3);

    /** 权重和：两套方案都应为 1，供自检与测试断言；偏离说明权重配置被改错。 */
    fun weightSum(): Double = pitchWeight + consistencyWeight
}

/** 排序条目：总分、两项原始分与两项贡献占比；rank 从 1 起编。 */
data class WeightedEntry(
    val sampleId: String,
    val rank: Int,
    val totalScore: Double,
    val pitchScore: Double,
    val consistencyScore: Double,
    val pitchShare: Double,
    val consistencyShare: Double
)

/** 错误码：排序入参问题统一枚举表达，宿主层不抛异常。 */
enum class RingpitchweightErrorCode {
    /** 样本列表为空 */
    EMPTY_SAMPLES,

    /** TopK 小于等于零 */
    INVALID_TOP_K,

    /** 全部样本都不满足打分条件 */
    NO_VALID_SAMPLE
}

/** 宿主状态：Ranked 出排序结果，Invalid 带错误码，Empty 表示尚未排序。 */
sealed class RingpitchweightState {
    /** 排序成功：条目按总分降序，scheme 记录本套权重。 */
    data class Ranked(
        val entries: List<WeightedEntry>,
        val scheme: WeightScheme,
        val topK: Int
    ) : RingpitchweightState()

    /** 排序失败。 */
    data class Invalid(
        val code: RingpitchweightErrorCode,
        val message: String
    ) : RingpitchweightState()

    /** 初始空态。 */
    data object Empty : RingpitchweightState()
}

/** 宿主事件：Rank 触发排序，SwitchScheme 换权重方案重排，Reset 回空态。 */
sealed class RingpitchweightEvent {
    data class Rank(
        val samples: List<RingpitchSample>,
        val topK: Int,
        val scheme: WeightScheme
    ) : RingpitchweightEvent()

    data class SwitchScheme(val scheme: WeightScheme) : RingpitchweightEvent()
    data object Reset : RingpitchweightEvent()
}

/** 打分参考区间常量：音高下限/上限对应闷浊与清脆两端，超出区间按边界截断。 */
object RingpitchweightBounds {
    /** 叩音评分下限（赫兹）：低于此音高记 0 分。 */
    const val PITCH_LOW_HZ: Double = 800.0

    /** 叩音评分上限（赫兹）：高于此音高记满分。 */
    const val PITCH_HIGH_HZ: Double = 2400.0

    /** 音高评分区间描述，供界面参考说明取用。 */
    fun pitchRangeText(): String = "[$PITCH_LOW_HZ, $PITCH_HIGH_HZ] 赫兹"

    /** 音高评分跨度：线性归一化的分母，抽出常量避免宿主件重复相减。 */
    fun pitchSpanHz(): Double = PITCH_HIGH_HZ - PITCH_LOW_HZ
}
