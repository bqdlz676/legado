package io.legado.app.core.host.plumstem

/**
 * 梅纹压印·枝段转折模型：枝段数与转折角推每段长、总折角与是否过折，纯 JVM 纯整数。
 *
 * 为什么阈值取 6：总折角超过 6 度即过折、枝形易折损；角度累加走 Long 防整型溢出。
 */

/** 转折归因：READY 折角合度；OVER_FOLD 过折；NO_SEGMENT 枝段为零；INVALID 入参非法。 */
enum class StemReason {
    READY,
    OVER_FOLD,
    NO_SEGMENT,
    INVALID,
}

/**
 * 转折结论（全部整数，禁 null 兜底）。
 *
 * @property reason 转折归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常出梅纹枝段。
 * @property segmentCount 枝段数（入参原值）。
 * @property branchLength 枝长（入参原值）。
 * @property totalAngle 总折角 = 各段转折角之和（整数度，Long 累加）。
 * @property segmentLength 每段长 = 枝长 / 枝段数（整数商）。
 * @property segmentRemainder 枝长余量 = 枝长 % 枝段数。
 * @property overFold 是否过折（总折角 >6）。
 * @property advisedAngle 建议折角上限 = 6 度。
 */
data class StemResolution(
    val reason: StemReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val segmentCount: Int,
    val branchLength: Int,
    val totalAngle: Long,
    val segmentLength: Int,
    val segmentRemainder: Int,
    val overFold: Boolean,
    val advisedAngle: Int,
)

/** 事件封闭集合：壳层发动作，转折规则收口在 [PlumstemHost]。 */
sealed interface StemEvent {

    /** 按枝段数、枝长、各段转折角收口；负值落 Failed，段数为零落 Empty，过折落 Degraded。 */
    data class Inspect(
        val segmentCount: Int,
        val branchLength: Int,
        val angles: List<Int>,
        val nowMs: Long,
    ) : StemEvent

    /** 复位：清空转折结论（累计统计不清零）。 */
    data object Reset : StemEvent
}

/** 收口标记：READY 合度；OVER_FOLD 过折；NO_SEGMENT 无枝段；INVALID 入参非法。 */
enum class StemMark {
    READY,
    OVER_FOLD,
    NO_SEGMENT,
    INVALID,
}

/** 宿主显式四态：Ready 折角合度；Degraded 过折；Empty 枝段为零；Failed 入参非法。 */
sealed interface StemStage {

    data object Ready : StemStage

    data object Degraded : StemStage

    data object Empty : StemStage

    data object Failed : StemStage
}
