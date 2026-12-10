package io.legado.app.core.host.sluiceweight

/**
 * 排序归因码：READY 排成；EMPTY_LIST 入参为空；ALL_INVALID 渠段全被剔；SCHEME_INVALID 权重组合非法。
 * 为什么空列表与全非法分码：空是壳层没喂数据，全非法是数据质量问题，处置路径不同。
 */
enum class SluiceWeightReason {
    READY,
    EMPTY_LIST,
    ALL_INVALID,
    SCHEME_INVALID,
}

/** 渠段记录：id 为稳定标识；discharge 输水量（立方米每秒）；leakage 渗漏率，取值 0..1。 */
data class SluiceSegment(
    val id: String,
    val discharge: Double,
    val leakage: Double,
)

/** 两套内置权重口径：水量优先看输水能力，渗漏优先压低损失段。 */
enum class WeightSchemeKind {
    DISCHARGE_FIRST,
    LEAKAGE_FIRST,
}

/**
 * 权重方案：输水量权重与渗漏扣减权重。
 * 为什么渗漏进扣减项：渗漏是损失不是收益，方向必须为负，不能与输水同向加分。
 */
data class WeightScheme(
    val kind: WeightSchemeKind,
    val name: String,
    val wDischarge: Double,
    val wLeakage: Double,
)

/**
 * 单段得分与贡献分解。
 *
 * @property normDischarge 输水量归一化值（除以全段最大输水）。
 * @property normLeakage 渗漏率归一化值（除以全段最大渗漏）。
 * @property dischargePart 输水贡献 = wD·normD（非负）。
 * @property leakPart 渗漏扣减 = -wL·normL（非正）。
 * @property score 综合分 = dischargePart + leakPart。
 * @property rank 名次，1 起。
 */
data class SluiceScore(
    val id: String,
    val discharge: Double,
    val leakage: Double,
    val normDischarge: Double,
    val normLeakage: Double,
    val dischargePart: Double,
    val leakPart: Double,
    val score: Double,
    val rank: Int,
)

/**
 * 排序结论；全部字段非空，失败态列表为空哨兵，禁 null 出壳。
 *
 * @property scores 全量有效段名次表。
 * @property topScores 前 K 名切片。
 * @property segmentTotal 入参段数（含被剔）。
 * @property invalidCount 被剔段数。
 * @property meanDischarge 有效段平均输水。
 * @property meanLeakage 有效段平均渗漏率。
 */
data class SluiceRankResolution(
    val reason: SluiceWeightReason,
    val resolved: Boolean,
    val schemeName: String,
    val schemeKind: WeightSchemeKind,
    val topK: Int,
    val scores: List<SluiceScore>,
    val topScores: List<SluiceScore>,
    val segmentTotal: Int,
    val invalidCount: Int,
    val meanDischarge: Double,
    val meanLeakage: Double,
    val messageKey: String,
)

/** 壳层事件封闭集合：排序走 Rank，复位走 Reset。 */
sealed interface SluiceWeightEvent {

    /** 按方案对渠段排序，取前 K；k 会被夹到 [1, 有效段数]。 */
    data class Rank(
        val segments: List<SluiceSegment>,
        val kind: WeightSchemeKind,
        val k: Int,
        val nowMs: Long,
    ) : SluiceWeightEvent

    /** 复位：结论回空态，累计台账不清零。 */
    data object Reset : SluiceWeightEvent
}
