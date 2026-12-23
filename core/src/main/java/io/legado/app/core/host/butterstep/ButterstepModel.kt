package io.legado.app.core.host.butterstep

/**
 * 蝶翅脉序包：翅脉数与翼宽推算每脉间距，纯 JVM 纯整数，本包独立声明，不引用其他宿主包。
 */

/**
 * 翅脉间距测算结果（全部整数，禁 null 兜底）。
 *
 * @property veinCount 翅脉数（入参原值）。
 * @property wingWidth 翼宽（入参原值）。
 * @property spacing 每脉间距（翼宽 / 脉数，整数商）。
 * @property tooDense 是否过密（间距 < 3）。
 * @property advisedVeins 建议脉数（过密时按目标间距 3 回推，下限 1）。
 */
data class StepResult(
    val veinCount: Int,
    val wingWidth: Int,
    val spacing: Int,
    val tooDense: Boolean,
    val advisedVeins: Int,
)

/** 事件封闭集合：壳层发动作，脉序规则收口在 [ButterstepHost]。 */
sealed interface StepEvent {

    /** 按脉数与翼宽测算；负值落 Failed，脉数或翼宽为 0 落 Empty。 */
    data class Measure(
        val veinCount: Int,
        val wingWidth: Int,
        val nowMs: Long,
    ) : StepEvent

    /** 复位：清空测算结果（累计统计不清零）。 */
    data object Reset : StepEvent
}

/** 收口标记：READY 间距合规；DENSE 过密待减脉；VEIN_ZERO 脉数为零；WIDTH_ZERO 翼宽为零；INVALID 入参非法。 */
enum class StepMark {
    READY,
    DENSE,
    VEIN_ZERO,
    WIDTH_ZERO,
    INVALID,
}

/** 宿主显式四态：Ready 间距合规；Degraded 脉序过密；Empty 脉数或翼宽为零；Failed 入参非法。 */
sealed interface StepStage {

    data object Ready : StepStage

    data object Degraded : StepStage

    data object Empty : StepStage

    data object Failed : StepStage
}
