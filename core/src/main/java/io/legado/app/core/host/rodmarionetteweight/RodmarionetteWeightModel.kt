package io.legado.app.core.host.rodmarionetteweight

// 杖头傀儡剧目排序：按自由度与演出时长双权重算总分，输出 TopK 与逐条贡献分解。
// 本文件装契约、两套权重方案与错误码；归一化与排序在 Host。

/** 错误码：0 通过；候选为空、K 非法、候选含非法条目分别成码。 */
object RodmarionetteWeightCode {
    const val OK = 0
    const val EMPTY_CANDIDATES = 1
    const val BAD_K = 2
    const val INVALID_CANDIDATE = 3
}

/** 剧目候选契约。freedom 为可动自由度（档），durationMin 为演出时长（分钟）。 */
data class ShowCandidate(
    val id: String,
    val freedom: Int,
    val durationMin: Double
)

/** 权重方案契约。两段权重之和约定为 1.0；
 *  Host 不强制归一化调用方传入的方案，只按给定权重加权。 */
data class WeightScheme(
    val name: String,
    val freedomWeight: Double,
    val durationWeight: Double
) {
    /** 权重和校验：展示层据此提醒方案配置是否失衡。 */
    val weightSum: Double
        get() = freedomWeight + durationWeight
}

/** 预置两套方案：
 *  FLEXIBLE 灵活派：偏重自由度，适合炫技场；
 *  DURATION 时长派：偏重时长，适合长场排期。 */
object WeightSchemePreset {
    val FLEXIBLE = WeightScheme("灵活派", 0.6, 0.4)
    val DURATION = WeightScheme("时长派", 0.4, 0.6)

    /** 按名取方案；查无此名回退灵活派，保证调用方永远拿到确定方案。 */
    fun byName(name: String): WeightScheme {
        return when (name) {
            DURATION.name -> DURATION
            else -> FLEXIBLE
        }
    }
}

/** 逐条贡献分解：freedomScore / durationScore 为归一化后的段分（0–1），
 *  total 为两段按方案权重加权后的总分。 */
data class ScoreBreakdown(
    val freedomScore: Double,
    val durationScore: Double,
    val total: Double,
    val schemeName: String
)

/** 排序条目契约。rank 从 1 开始；valid 为 false 时 reason 说明落选原因。 */
data class RankedShow(
    val id: String,
    val rank: Int,
    val breakdown: ScoreBreakdown,
    val valid: Boolean,
    val reason: String
)

/** 排序结果契约：entries 为 TopK 条目；errorCode 标明整批是否可用于展示。 */
data class WeightRankResult(
    val entries: List<RankedShow>,
    val errorCode: Int
) {
    val isValid: Boolean
        get() = errorCode == RodmarionetteWeightCode.OK
}

/** 归一化锚点：同值样本段分取中性 0.5，避免除零把同质剧目打成零分。 */
object RodmarionetteWeightAnchor {
    const val NEUTRAL_SEGMENT = 0.5
    const val MIN_K = 1
    const val SEG_LOW = 0.33
    const val SEG_HIGH = 0.66
}

/** 候选审计标记：自由度与时长分别亮灯，供录入页定位不合格项。 */
data class ShowCandidateAudit(
    val freedomOk: Boolean,
    val durationOk: Boolean
) {
    val allOk: Boolean
        get() = freedomOk && durationOk
}

/** 段分标签：低 / 中 / 高，把归一化段分翻成可读档位。 */
object WeightSegmentLabel {
    fun of(segment: Double): String {
        return when {
            segment < RodmarionetteWeightAnchor.SEG_LOW -> "低"
            segment > RodmarionetteWeightAnchor.SEG_HIGH -> "高"
            else -> "中"
        }
    }
}
