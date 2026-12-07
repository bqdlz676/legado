package io.legado.app.core.host.petalstep

/**
 * 花瓣步幅包：花瓣数与每瓣步长推算花宽并对照边宽判断是否缩瓣，纯 JVM 纯整数，本包独立声明。
 */

/**
 * 花瓣宽幅测算结果（全部整数，禁 null 兜底）。
 *
 * @property petalCount 花瓣数（入参原值）。
 * @property step 每瓣步长（入参原值）。
 * @property edgeWidth 边宽（入参原值）。
 * @property flowerWidth 单花宽。
 * @property totalWidth 总宽（整朵花在花边中所占宽幅）。
 * @property needShrink 总宽是否超出边宽、需要缩瓣。
 * @property fitStep 缩瓣后建议保留的每瓣步长。
 */
data class StepResult(
    val petalCount: Int,
    val step: Int,
    val edgeWidth: Int,
    val flowerWidth: Int,
    val totalWidth: Int,
    val needShrink: Boolean,
    val fitStep: Int,
)

/** 事件封闭集合：壳层发动作，测算规则收口在 [PetalstepHost]。 */
sealed interface StepEvent {

    /** 按花瓣数、步长、边宽测算；非法入参落 Failed，花瓣数或步长为 0 落 Empty。 */
    data class Adjust(
        val petalCount: Int,
        val step: Int,
        val edgeWidth: Int,
        val nowMs: Long,
    ) : StepEvent

    /** 复位：清空测算结果（累计统计不清零）。 */
    data object Reset : StepEvent
}

/** 收口标记：READY 宽幅合规；SHRINK 超边需缩瓣；PETALS_ZERO 花瓣数为零；STEP_ZERO 步长为零；INVALID 入参非法。 */
enum class StepMark {
    READY,
    SHRINK,
    PETALS_ZERO,
    STEP_ZERO,
    INVALID,
}

/** 宿主显式四态：Ready 宽幅合规；Degraded 超边待缩瓣；Empty 花瓣数或步长为零；Failed 入参非法。 */
sealed interface StepStage {

    data object Ready : StepStage

    data object Degraded : StepStage

    data object Empty : StepStage

    data object Failed : StepStage
}
