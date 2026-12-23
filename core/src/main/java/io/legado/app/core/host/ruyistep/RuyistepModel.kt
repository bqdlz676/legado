package io.legado.app.core.host.ruyistep

/**
 * 如意云头高宽配比模型：云头高与头宽推高宽比（千分比）、是否过扁与建议头数，纯 JVM 纯整数。
 *
 * 为什么用千分比：云头高宽比常落在个位数百分比，乘 1000 取整可避开小数，阈值 600 即 0.600。
 */

/** 配比归因：READY 配比正常；HEIGHT_ZERO 云头高为零；TOO_FLAT 高宽比过扁；INVALID 入参非法。 */
enum class StepReason {
    READY,
    HEIGHT_ZERO,
    TOO_FLAT,
    INVALID,
}

/**
 * 配比结论（全部整数，禁 null 兜底）。
 *
 * @property reason 配比归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常出如意云头纹。
 * @property headHeight 云头高（入参原值）。
 * @property headWidth 头宽（入参原值）。
 * @property ratioPerMille 高宽比千分比 = 高 * 1000 / 宽（整数商）。
 * @property flat 是否过扁（千分比 < 600）。
 * @property suggestCount 建议头数；过扁时减半仍保底 1，正常时按头宽对基准头宽取整。
 */
data class StepResolution(
    val reason: StepReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val headHeight: Int,
    val headWidth: Int,
    val ratioPerMille: Int,
    val flat: Boolean,
    val suggestCount: Int,
)

/** 事件封闭集合：壳层发动作，配比规则收口在 [RuyistepHost]。 */
sealed interface StepEvent {

    /** 按云头高、头宽配比；负值或头宽为零落 Failed，云头高为零落 Empty，过扁落 Degraded。 */
    data class Inspect(
        val headHeight: Int,
        val headWidth: Int,
        val nowMs: Long,
    ) : StepEvent

    /** 复位：清空配比结论（累计统计不清零）。 */
    data object Reset : StepEvent
}

/** 收口标记：READY 正常；HEIGHT_ZERO 云头高为零；TOO_FLAT 过扁；INVALID 入参非法。 */
enum class StepMark {
    READY,
    HEIGHT_ZERO,
    TOO_FLAT,
    INVALID,
}

/** 宿主显式四态：Ready 正常；Degraded 过扁；Empty 云头高为零；Failed 入参非法。 */
sealed interface StepStage {

    data object Ready : StepStage

    data object Degraded : StepStage

    data object Empty : StepStage

    data object Failed : StepStage
}
