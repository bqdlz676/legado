package io.legado.app.core.host.fishstep

/**
 * 鱼纹压印·尾摆幅度模型：鱼身长与尾摆角（整数度）推尾端偏移、是否出框与建议角，纯 JVM 纯整数。
 *
 * 为什么偏移用角度线性逼近：纯整数环境不引浮点三角表，尾端偏移按身长乘角度除 180 取整；
 * 鱼宽按身长四分之一记，半框为鱼宽之半；偏移只在严格大于半框时判出框，等于边界不判出。
 */

/** 摆尾归因：READY 收框；NO_SWING 摆角为零；OUT_OF_FRAME 尾端出框；INVALID 入参非法。 */
enum class StepReason {
    READY,
    NO_SWING,
    OUT_OF_FRAME,

    /** 预留，尚未接线：入参非法当前只置 StepMark.INVALID 与 reasonCode，未回填本归因。 */
    INVALID,
}

/**
 * 摆尾结论（全部整数，禁 null 兜底）。
 *
 * @property reason 摆尾归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否收框可落纹。
 * @property bodyLength 鱼身长（入参原值）。
 * @property tailAngle 尾摆角（入参原值，整数度）。
 * @property fishWidth 鱼宽（身长 / 4 的整数商）。
 * @property halfFrame 半框（鱼宽 / 2）。
 * @property tailOffset 尾端偏移（身长 * 角度 / 180 的整数商）。
 * @property outOfFrame 是否出框（偏移 > 半框）。
 * @property advisedAngle 建议角（半框 * 180 / 身长 的整数商）。
 */
data class StepResolution(
    val reason: StepReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val bodyLength: Int,
    val tailAngle: Int,
    val fishWidth: Int,
    val halfFrame: Int,
    val tailOffset: Int,
    val outOfFrame: Boolean,
    val advisedAngle: Int,
)

/** 事件封闭集合：壳层发动作，摆尾规则收口在 [FishstepHost]。 */
sealed interface StepEvent {

    /** 按身长、摆角估算；身长为零或负、角度越界落 Failed，零角落 Empty，出框落 Degraded。 */
    data class Sway(
        val bodyLength: Int,
        val tailAngle: Int,
        val nowMs: Long,
    ) : StepEvent

    /** 复位：清空摆尾结论（累计统计不清零）。 */
    data object Reset : StepEvent
}

/** 收口标记：READY 收框；NO_SWING 零角；OUT_OF_FRAME 出框；INVALID 非法。 */
enum class StepMark {
    READY,
    NO_SWING,
    OUT_OF_FRAME,
    INVALID,
}

/** 宿主显式四态：Ready 正常；Degraded 出框；Empty 零角；Failed 入参非法。 */
sealed interface StepStage {

    data object Ready : StepStage

    data object Degraded : StepStage

    data object Empty : StepStage

    data object Failed : StepStage
}
