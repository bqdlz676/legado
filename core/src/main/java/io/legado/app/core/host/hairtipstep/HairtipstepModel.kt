package io.legado.app.core.host.hairtipstep

/**
 * 齐毫分阶注记模型：按笔头长把一批笔毫归入五道工序阶（选毫/梳毛/齐锋/扎头/装杆），纯 JVM 纯双精度。
 *
 * 为什么按长度落阶：齐毫工序以笔锋长短分工序，长度档是车间排单的直接依据；边界归属必须写死，
 * 否则同一临界笔毫会在两道工序间反复横跳，排单重复。
 */

/** 齐毫归因：READY 落阶正常；TIP_ZERO 笔头长为零；TOO_LONG 超长；INVALID 非法入参。 */
enum class StepReason {
    READY,
    TIP_ZERO,
    TOO_LONG,
    INVALID,
}

/** 五道工序阶：SELECT 选毫；COMB 梳毛；ALIGN 齐锋；TIE 扎头；MOUNT 装杆。 */
enum class StepTier {
    SELECT,
    COMB,
    ALIGN,
    TIE,
    MOUNT,
}

/**
 * 落阶结论（全部确定值，禁 null 兜底）。
 *
 * @property reason 落阶归因。
 * @property messageKey 文案键。
 * @property adviceKey 建议键。
 * @property resolved 是否可正常排阶。
 * @property tipLength 入参笔头长（毫米，原值回显）。
 * @property tier 落入工序阶。
 * @property tierIndex 阶序 1–5，便于按序排单。
 * @property lowerBound 本阶下限（含）。
 * @property upperBound 本阶上限（不含，末阶含上限）。
 * @property boundaryRule 边界归属说明键。
 * @property reasonCode 归因码：常规为 0。
 */
data class StepResolution(
    val reason: StepReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val tipLength: Double,
    val tier: StepTier,
    val tierIndex: Int,
    val lowerBound: Double,
    val upperBound: Double,
    val boundaryRule: String,
    val reasonCode: Int,
)

/** 事件封闭集合：壳层发动作，分阶规则收口在 [HairtipstepHost]。 */
sealed interface StepEvent {

    /** 按笔头长落阶；负值与 NaN 落 Failed，零值落 Empty，超长落 Degraded。 */
    data class Inspect(
        val tipLength: Double,
        val nowMs: Long,
    ) : StepEvent

    /** 复位：清空落阶结论（累计统计不清零）。 */
    data object Reset : StepEvent
}

/** 收口标记：READY 正常；TIP_ZERO 零值；TOO_LONG 超长；INVALID 非法。 */
enum class StepMark {
    READY,
    TIP_ZERO,
    TOO_LONG,
    INVALID,
}

/** 宿主显式四态：Ready 正常；Degraded 超长；Empty 零值；Failed 非法入参。 */
sealed interface StepStage {

    data object Ready : StepStage

    data object Degraded : StepStage

    data object Empty : StepStage

    data object Failed : StepStage
}
