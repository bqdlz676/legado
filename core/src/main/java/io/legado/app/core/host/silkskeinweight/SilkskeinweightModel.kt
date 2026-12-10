package io.legado.app.core.host.silkskeinweight

/**
 * 双权重排序模型：按针数密度与耗线量给绣品排序，输出 TopK 与逐条贡献分解，纯 JVM 纯数值。
 *
 * 为什么拆密度与耗线量两段：针数多不等于费线——密绣小件针数密但线短，
 * 疏绣大件针数稀但线长；两段分别归一再加权，排序结论才不会被单一维度带偏。
 */

/** 权重方案：BALANCED 均衡（两段各半）；FINE_FIRST 精细优先（密度占七成，耗线占三成）。 */
enum class WeightScheme(
    val densityWeight: Double,
    val threadWeight: Double,
) {
    BALANCED(0.5, 0.5),
    FINE_FIRST(0.7, 0.3),
}

/** 排序归因：READY 正常出榜；EMPTY_BATCH 有效绣品为空；INVALID_ITEM 入参有非法绣品；NAN_INPUT 含非数。 */
enum class WeightReason {
    READY,
    EMPTY_BATCH,
    INVALID_ITEM,
    NAN_INPUT,
}

/**
 * 待排序绣品条目（入参原值，不做改动）。
 *
 * @property id 绣品标识。
 * @property stitchCount 针数。
 * @property areaMm2 绣面面积（平方毫米），密度 = 针数 / 面积；面积必须大于零。
 * @property threadLengthMm 耗线量（毫米）。
 */
data class WeightItem(
    val id: String,
    val stitchCount: Long,
    val areaMm2: Double,
    val threadLengthMm: Double,
)

/**
 * 榜单条目（排序后的确定结论，字段全部非空）。
 *
 * @property rank 名次，从 1 起。
 * @property id 绣品标识。
 * @property score 综合得分 = 密度权重 × 归一密度 + 耗线权重 × 归一耗线。
 * @property densityRaw 原始针数密度（针每平方毫米）。
 * @property threadRaw 原始耗线量（毫米）。
 * @property densityShare 针数段贡献占比 = 密度段加权分 / 综合得分；得分零时回 0.5。
 * @property threadShare 耗线段贡献占比 = 耗线段加权分 / 综合得分；得分零时回 0.5。
 */
data class WeightEntry(
    val rank: Int,
    val id: String,
    val score: Double,
    val densityRaw: Double,
    val threadRaw: Double,
    val densityShare: Double,
    val threadShare: Double,
)

/**
 * 一批绣品的排序结论。
 *
 * @property reason 归因。
 * @property messageKey 文案键。
 * @property adviceKey 建议键。
 * @property resolved 是否出了有效榜单。
 * @property scheme 本次采用的权重方案。
 * @property entryCount 有效条目数。
 * @property topKCount 榜单保留的前 K 条数。
 * @property entries 全量排序条目。
 * @property topEntries 前 K 条目。
 */
data class WeightResolution(
    val reason: WeightReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val scheme: WeightScheme,
    val entryCount: Int,
    val topKCount: Int,
    val entries: List<WeightEntry>,
    val topEntries: List<WeightEntry>,
)

/** 事件封闭集合：壳层发动作，排序规则收口在 [SilkskeinweightHost]。 */
sealed interface WeightEvent {

    /** 按方案给一批绣品排序，保留前 K；非法条目剔除并计数。 */
    data class Rank(
        val items: List<WeightItem>,
        val scheme: WeightScheme,
        val topK: Int,
        val nowMs: Long,
    ) : WeightEvent

    /** 复位：清空榜单结论（累计统计不清零）。 */
    data object Reset : WeightEvent
}

/** 收口标记与归因同构。 */
enum class WeightMark {
    READY,
    EMPTY_BATCH,
    INVALID_ITEM,
    NAN_INPUT,
}

/** 宿主显式三态：Ready 已出榜；Empty 有效批次为空；Failed 批次含非法/非数条目。 */
sealed interface WeightStage {

    data object Ready : WeightStage

    data object Empty : WeightStage

    data object Failed : WeightStage
}
