package io.legado.app.core.host.willowweight

/**
 * 柳族枝干双权重排序模型：按枝长与直径两套权重排序，输出主枝 TopK 与贡献分解。
 *
 * 为什么拆两套权重：修长型冠幅看枝长，壮实型冠幅看直径；壳层按造型口径切换，
 * 本层只负责归一化、加权、排序与分解，不绑定具体审美口径。纯 JVM 纯数据，不碰平台类型。
 */

/** 权重方案：LENGTH_FIRST 长度为主（0.7 长 / 0.3 径）；DIAMETER_FIRST 直径为主（0.3 长 / 0.7 径）。 */
enum class WeightScheme {
    LENGTH_FIRST,
    DIAMETER_FIRST,
}

/** 排序归因：READY 排序正常；EMPTY 枝列表为空；INVALID 枝长/直径非法；K_INVALID 取头数越界。 */
enum class WeightReason {
    READY,
    EMPTY,
    INVALID,
    K_INVALID,
}

/**
 * 待排序枝干。
 *
 * @property branchId 枝编号，用于同分决胜与回链，必须唯一由壳层保证。
 * @property length 枝长（mm），必须 ≥0 且非 NaN。
 * @property diameter 枝径（mm），必须 ≥0 且非 NaN。
 */
data class WeightBranch(
    val branchId: Int,
    val length: Double,
    val diameter: Double,
)

/**
 * 排序后单行结果。
 *
 * @property rank 名次（1 起）。
 * @property lengthPortion 得分中长度分量占比（0–1）；总分退化时记 0。
 * @property diameterPortion 得分中直径分量占比（0–1）。
 * @property topShare 该枝得分占入参总分的比例（0–1）；总分为 0 时记 0。
 */
data class RankedBranch(
    val branchId: Int,
    val length: Double,
    val diameter: Double,
    val rawScore: Double,
    val lengthPortion: Double,
    val diameterPortion: Double,
    val topShare: Double,
    val rank: Int,
)

/**
 * 排序结论（全部字段不可变，禁 null 兜底）。
 *
 * @property reason 归因；messageKey 文案键；adviceKey 建议键。
 * @property resolved 是否可正常出 TopK。
 * @property scheme 本次采用的权重方案。
 * @property branchCount 入参枝干数。
 * @property requestedK 请求取头数。
 * @property topK 上榜枝干，按名次升序；空结论为空表。
 * @property totalScore 入参全部枝干得分合计。
 */
data class WeightResolution(
    val reason: WeightReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val scheme: WeightScheme,
    val branchCount: Int,
    val requestedK: Int,
    val topK: List<RankedBranch>,
    val totalScore: Double,
)

/** 事件封闭集合：壳层发动作，排序规则收口在 [WillowweightHost]。 */
sealed interface WeightEvent {

    /** 按枝列表、取头数与方案排序；非法入参落 Failed，空表落 Empty。 */
    data class Inspect(
        val branches: List<WeightBranch>,
        val k: Int,
        val scheme: WeightScheme,
        val nowMs: Long,
    ) : WeightEvent

    /** 切换权重方案：沿用上一次入参重排；尚无入参时落 Empty，不清累计统计。 */
    data class SwitchScheme(
        val scheme: WeightScheme,
        val nowMs: Long,
    ) : WeightEvent

    /** 复位：清空排序结论（累计统计不清零）。 */
    data object Reset : WeightEvent
}

/** 收口标记：READY 正常；EMPTY 空表；INVALID 枝参数非法；K_INVALID 取头数越界。 */
enum class WeightMark {
    READY,
    EMPTY,
    INVALID,
    K_INVALID,
}

/** 宿主显式四态：Ready 正常；Degraded 全零可出零分榜；Empty 空表；Failed 非法。 */
sealed interface WeightStage {

    data object Ready : WeightStage

    data object Degraded : WeightStage

    data object Empty : WeightStage

    data object Failed : WeightStage
}
