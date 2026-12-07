package io.legado.app.core.host.brightstep

/**
 * 亮度微调档位纯数据模型（纯 JVM 整数计算，不做渲染、不碰系统设置）。
 *
 * 本包收口：当前亮度叠加用户微调档位，步长随当前亮度自适应——近暗端步长小、近亮端步长大；
 * 输出新亮度、是否触下限 / 上限。不持有平台类型，事件、标记、状态独立声明，不引用其他 host 包。
 */

/**
 * 微调输出快照（不可变，外部只读）。
 *
 * @property current 微调后的亮度，合法域 [0, 100]。
 * @property step 本次采用的自适应步长，合法域 [1, 5]。
 * @property appliedDelta 本次实际叠加的档位（带符号）。
 * @property floorHit 是否触下限（新亮度为 0）。
 * @property ceilingHit 是否触上限（新亮度为 100）。
 */
data class StepState(
    val current: Int,
    val step: Int,
    val appliedDelta: Int,
    val floorHit: Boolean,
    val ceilingHit: Boolean,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [BrightstepHost]。 */
sealed interface BrightstepEvent {

    /** 叠加微调档位；正数加亮，负数压暗，合法域 [-10, 10]。 */
    data class Adjust(val deltaSteps: Int) : BrightstepEvent

    /** 复位到未初始化态。 */
    data object Reset : BrightstepEvent
}

/** 本包内收口标记：常规 / 被拒 / 非法 / 越界钳制 / 触下限 / 触上限。 */
enum class BrightstepMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 档位越界（不在 [-10, 10]），状态不变并进 Failed。 */
    INVALID,

    /** 叠加结果越界被钳在合法域内。 */
    CLAMPED,

    /** 触下限，新亮度钉在 0。 */
    FLOORHIT,

    /** 触上限，新亮度钉在 100。 */
    CEILINGHIT,
}

/** 宿主四态：Ready / Degraded（钳制）/ Empty（未微调）/ Failed（携带 reason）。 */
sealed interface BrightstepStage {

    data object Ready : BrightstepStage

    data object Degraded : BrightstepStage

    data object Empty : BrightstepStage

    data object Failed : BrightstepStage
}
