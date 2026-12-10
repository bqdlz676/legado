package io.legado.app.core.host.batstep

/**
 * 蝠列间距包：蝠数与间距推算总占宽、末蝠余宽并判断是否需对称留白，纯 JVM 纯整数，本包独立声明。
 */

/**
 * 蝠列排布结果（全部整数，禁 null 兜底）。坏态也用确定字段表达，渲染层不必再判空。
 *
 * @property batCount 蝠数（入参原值）。
 * @property pitch 蝠间距（入参原值）。
 * @property frameWidth 框宽（入参原值）。
 * @property occupiedWidth 总占宽（蝠数 × 间距）。
 * @property remainder 末蝠余宽（框宽减总占宽，不足记 0）。
 * @property sideMargin 单侧留白（余宽 / 2，整数商）。
 * @property needSymmetric 是否有剩余宽度需要左右对称分配。
 * @property overflow 总占宽是否超出框宽。
 */
data class StepResult(
    val batCount: Int,
    val pitch: Int,
    val frameWidth: Int,
    val occupiedWidth: Int,
    val remainder: Int,
    val sideMargin: Int,
    val needSymmetric: Boolean,
    val overflow: Boolean,
)

/** 事件封闭集合：壳层发动作，排布规则收口在 [BatstepHost]。 */
sealed interface StepEvent {

    /** 按蝠数、间距、框宽排布；非法入参落 Failed，蝠数/间距/框宽为 0 落 Empty。 */
    data class Adjust(
        val batCount: Int,
        val pitch: Int,
        val frameWidth: Int,
        val nowMs: Long,
    ) : StepEvent

    /** 复位：清空排布结果（累计统计不清零）；统计留作观测打点，布局回到空态即可。 */
    data object Reset : StepEvent
}

/** 收口标记：READY 排布合规；OVERFLOW 超出框宽；BAT_ZERO 蝠数为零；PITCH_ZERO 间距为零；FRAME_ZERO 框宽为零；INVALID 入参非法。标记与阶段解耦，同一阶段可对应不同事件标记，便于按类型打点。 */
enum class StepMark {
    READY,
    OVERFLOW,
    BAT_ZERO,
    PITCH_ZERO,
    FRAME_ZERO,
    INVALID,
}

/** 宿主显式四态：Ready 排布合规；Degraded 超宽待收窄；Empty 蝠数/间距/框宽为零；Failed 入参非法。四态固定枚举，失败态不被后续常规事件覆盖回退。 */
sealed interface StepStage {

    data object Ready : StepStage

    data object Degraded : StepStage

    data object Empty : StepStage

    data object Failed : StepStage
}
