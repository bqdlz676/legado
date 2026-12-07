package io.legado.app.core.host.osmanthstep

/**
 * 桂花纹枝节排布模型：枝数与枝长推每枝节距、末枝余长与是否需减枝，纯 JVM 纯整数。
 *
 * 口径：枝数、枝长均 ≥0，枝数必须 >0；节距 = 枝长 / 枝数，余长 = 枝长 % 枝数；
 * 节距小于压纹基准粒径判枝节相压，需减枝。基准粒径为本包常量，不另收粒径入参。
 */

/** 枝节归因：READY 排布正常；LENGTH_ZERO 枝长为零；CROWDED 需减枝；INVALID 入参非法。 */
enum class StepReason {
    READY,
    LENGTH_ZERO,
    CROWDED,
    INVALID,
}

/**
 * 枝节结论（全部整数，禁 null 兜底）。
 *
 * @property reason 枝节归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常出桂花枝节。
 * @property branchCount 枝数（入参原值）。
 * @property branchLength 枝长（入参原值）。
 * @property nodePitch 每枝节距 = 枝长 / 枝数（整数商）。
 * @property tailRemainder 末枝余长 = 枝长 % 枝数。
 * @property reduceBranches 是否需减枝（节距 < 基准粒径）。
 */
data class StepResolution(
    val reason: StepReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val branchCount: Int,
    val branchLength: Int,
    val nodePitch: Int,
    val tailRemainder: Int,
    val reduceBranches: Boolean,
)

/** 事件封闭集合：壳层发动作，枝节规则收口在 [OsmanthstepHost]。 */
sealed interface StepEvent {

    /** 按枝数、枝长排布；负值或枝数为零落 Failed，枝长为零落 Empty，需减枝落 Degraded。 */
    data class Inspect(
        val branchCount: Int,
        val branchLength: Int,
        val nowMs: Long,
    ) : StepEvent

    /** 复位：清空枝节结论（累计统计不清零）。 */
    data object Reset : StepEvent
}

/** 收口标记：READY 正常；LENGTH_ZERO 枝长为零；CROWDED 需减枝；INVALID 入参非法。 */
enum class StepMark {
    READY,
    LENGTH_ZERO,
    CROWDED,
    INVALID,
}

/** 宿主显式四态：Ready 正常；Degraded 需减枝；Empty 枝长为零；Failed 入参非法。 */
sealed interface StepStage {

    data object Ready : StepStage

    data object Degraded : StepStage

    data object Empty : StepStage

    data object Failed : StepStage
}
