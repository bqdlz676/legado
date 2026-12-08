package io.legado.app.core.host.orchidstep

/**
 * 兰叶弯度包：叶长与弯度（整数度）推算叶尖偏移，纯 JVM 纯整数，本包独立声明，不引用其他宿主包。
 */

/**
 * 弯度出框测算结果（全部整数，禁 null 兜底）。
 *
 * @property leafLength 叶长（入参原值）。
 * @property bendDeg 弯度（入参原值，整数度 0–90）。
 * @property pageWidth 本宽（入参原值）。
 * @property tipOffset 叶尖偏移（叶长 × 弯度 / 90，整数商）。
 * @property outOfFrame 是否出框（偏移 > 本宽之半，等于边界不出框）。
 * @property advisedBend 建议弯度（出框时按半宽回推并夹到 0–90，否则回写原弯度）。
 */
data class StepResult(
    val leafLength: Int,
    val bendDeg: Int,
    val pageWidth: Int,
    val tipOffset: Int,
    val outOfFrame: Boolean,
    val advisedBend: Int,
)

/** 事件封闭集合：壳层发动作，弯度规则收口在 [OrchidStepHost]。 */
sealed interface StepEvent {

    /** 按叶长、弯度与本宽测算；负值、弯度越界落 Failed，叶长或本宽为 0 落 Empty。 */
    data class Measure(
        val leafLength: Int,
        val bendDeg: Int,
        val pageWidth: Int,
        val nowMs: Long,
    ) : StepEvent

    /** 复位：清空测算结果（累计统计不清零）。 */
    data object Reset : StepEvent
}

/** 收口标记：READY 未出框；BREACH 叶尖出框；LENGTH_ZERO 叶长为零；WIDTH_ZERO 本宽为零；INVALID 入参非法。 */
enum class StepMark {
    READY,
    BREACH,
    LENGTH_ZERO,
    WIDTH_ZERO,
    INVALID,
}

/** 宿主显式四态：Ready 弯度合规；Degraded 叶尖出框待收弯；Empty 叶长或本宽为零；Failed 入参非法。 */
sealed interface StepStage {

    data object Ready : StepStage

    data object Degraded : StepStage

    data object Empty : StepStage

    data object Failed : StepStage
}
