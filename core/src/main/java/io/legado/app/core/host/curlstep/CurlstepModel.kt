package io.legado.app.core.host.curlstep

/**
 * 螭龙卷身卷距配比模型：逐卷递减量与线宽推相邻卷间隙、是否粘连与建议递降，纯 JVM 纯整数。
 *
 * 为什么间隙取差值：递减量是相邻两卷的径向间距，减去线宽即净余间隙；
 * 间距不大于线宽判粘连，建议递降抬到线宽加安全余量，全程不引入小数。
 */

/** 卷距归因：READY 间距正常；DROP_ZERO 递减量为零；WIDTH_ZERO 线宽为零；STUCK 相邻卷粘连；INVALID 入参非法。 */
enum class StepReason {
    READY,
    DROP_ZERO,
    WIDTH_ZERO,
    STUCK,
    INVALID,
}

/**
 * 卷距配比结论（全部整数，禁 null 兜底）。
 *
 * @property reason 卷距归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常出清晰卷距。
 * @property diameterDrop 逐卷递减量（入参原值）。
 * @property lineWidth 线宽（入参原值）。
 * @property gap 净余间隙 = 递减量 - 线宽（可为负）。
 * @property stuck 是否粘连（递减量 ≤ 线宽）。
 * @property suggestedDrop 建议递降（粘连时抬到线宽加安全余量，否则回显原值）。
 */
data class StepResolution(
    val reason: StepReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val diameterDrop: Int,
    val lineWidth: Int,
    val gap: Int,
    val stuck: Boolean,
    val suggestedDrop: Int,
)

/** 事件封闭集合：壳层发动作，卷距规则收口在 [CurlstepHost]。 */
sealed interface StepEvent {

    /** 按递减量、线宽判距；负值落 Failed，零值各落对应 Empty，粘连落 Degraded。 */
    data class Inspect(
        val diameterDrop: Int,
        val lineWidth: Int,
        val nowMs: Long,
    ) : StepEvent

    /** 复位：清空卷距结论（累计统计不清零）。 */
    data object Reset : StepEvent
}

/** 收口标记：READY 正常；DROP_ZERO 递减量为零；WIDTH_ZERO 线宽为零；STUCK 粘连；INVALID 入参非法。 */
enum class StepMark {
    READY,
    DROP_ZERO,
    WIDTH_ZERO,
    STUCK,
    INVALID,
}

/** 宿主显式四态：Ready 正常；Degraded 粘连；Empty 命中零值；Failed 入参非法。 */
sealed interface StepStage {

    data object Ready : StepStage

    data object Degraded : StepStage

    data object Empty : StepStage

    data object Failed : StepStage
}
