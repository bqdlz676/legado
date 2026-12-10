package io.legado.app.core.host.flexweight

/**
 * 双权重排序注记模型：按锋颖均匀度与耗毫两项给笔次打分排序，输出 TopK 与逐条贡献分解，纯 JVM。
 *
 * 为什么拆两段贡献：排序争议时要能回答「这一名次是匀度撑起来的还是省毫撑起来的」，
 * 故总分拆成锋颖段与耗毫段分别落库，壳层可逐条复盘权重倾向。
 */

/** 权重方案：BALANCED 均衡（匀度/省毫各半）；THRIFT 省毫优先（加重耗毫权重）。 */
enum class WeightScheme {
    BALANCED,
    THRIFT,
}

/** 排序归因：READY 正常；EMPTY_LIST 清单为空；INVALID_ITEM 条目非法；INVALID_K 取Top数非法；DEGRADED_CLAMP 取Top数超清单已钳制。 */
enum class WeightReason {
    READY,
    EMPTY_LIST,
    INVALID_ITEM,
    INVALID_K,
    DEGRADED_CLAMP,
}

/**
 * 待排条目：锋颖均匀度 evenness 与耗毫 wear 均取 0–100；wear 越低越耐耗，打分时按 100-wear 折算。
 *
 * @property id 笔次编号（稳定标识，平局时按编号升序兜底）。
 * @property evenness 锋颖均匀度 0–100，越高越好。
 * @property wear 耗毫程度 0–100，越低越好。
 */
data class WeightEntry(
    val id: String,
    val evenness: Double,
    val wear: Double,
)

/**
 * 单条排序结果（贡献分解落库）。
 *
 * @property id 笔次编号。
 * @property evenness 入参均匀度回显。
 * @property wear 入参耗毫回显。
 * @property evenPart 锋颖段得分 = 均匀度 × 匀度权重。
 * @property wearPart 耗毫段得分 = (100 - 耗毫) × 省毫权重。
 * @property total 两段之和，排序主键。
 * @property rank 全榜名次 1 起。
 */
data class RankRow(
    val id: String,
    val evenness: Double,
    val wear: Double,
    val evenPart: Double,
    val wearPart: Double,
    val total: Double,
    val rank: Int,
)

/**
 * 排序结论（全部确定值，禁 null 兜底）。
 *
 * @property reason 归因。
 * @property messageKey 文案键。
 * @property adviceKey 建议键。
 * @property resolved 是否可正常出榜。
 * @property scheme 本次权重方案。
 * @property topK 请求的取Top数。
 * @property effectiveK 实际落榜条数（越界已钳制）。
 * @property rows 全榜逐条分解。
 * @property topRows 落榜前段。
 * @property evenWeight 本次匀度权重。
 * @property wearWeight 本次省毫权重。
 * @property averageTotal 全榜总分均值。
 * @property reasonCode 归因码：常规为 0。
 */
data class WeightResolution(
    val reason: WeightReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val scheme: WeightScheme,
    val topK: Int,
    val effectiveK: Int,
    val rows: List<RankRow>,
    val topRows: List<RankRow>,
    val evenWeight: Double,
    val wearWeight: Double,
    val averageTotal: Double,
    val reasonCode: Int,
)

/** 事件封闭集合：壳层发动作，排序规则收口在 [FlexweightHost]。 */
sealed interface WeightEvent {

    /** 按清单、取Top数、权重方案出榜；空清单落 Empty，条目非法或 Top 数非法落 Failed。 */
    data class Rank(
        val entries: List<WeightEntry>,
        val topK: Int,
        val scheme: WeightScheme,
        val nowMs: Long,
    ) : WeightEvent

    /** 复位：清空榜单结论（累计统计不清零）。 */
    data object Reset : WeightEvent
}

/** 收口标记：READY 正常；EMPTY_LIST 空清单；INVALID_ITEM 条目非法；INVALID_K 取Top数非法；DEGRADED_CLAMP 已钳制。 */
enum class WeightMark {
    READY,
    EMPTY_LIST,
    INVALID_ITEM,
    INVALID_K,
    DEGRADED_CLAMP,
}

/** 宿主显式四态：Ready 正常；Degraded 已钳制；Empty 空清单；Failed 非法入参。 */
sealed interface WeightStage {

    data object Ready : WeightStage

    data object Degraded : WeightStage

    data object Empty : WeightStage

    data object Failed : WeightStage
}
