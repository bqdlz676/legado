package io.legado.app.core.host.inklotus

/**
 * 墨荷纯数据模型（为什么这样做：把花瓣层数与墨淡收口成不可变快照，层次感折算与
 * 糊片判定由 Host 归一后回填；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与
 * core/host 其他子包互不 import）。
 */

/**
 * 墨荷规格（不可变，外部只读）。
 *
 * @property petalLayers 花瓣层数，钳到 [1,9]，越界计 clamped（判据①）。
 * @property inkLightness 墨淡（0 浓 ~ 1 淡），钳到 [0,1]，越界计 clamped（判据②）。
 */
data class LotusSpec(
    val petalLayers: Int,
    val inkLightness: Float,
)

/**
 * 墨荷状态快照（不可变，外部只读）。
 *
 * @property spec 当前花瓣层数与墨淡；未设花瓣层数时为 Empty（判据⑥）。
 * @property layering 层次感 = min(1, 层数/9 × 0.7 + 墨淡 × 0.3)，钳到 [0,1]（判据③）。
 * @property mushy 是否糊成一片；layering < 0.25 时为 true（判据④）。
 */
data class LotusState(
    val spec: LotusSpec,
    val layering: Float,
    val mushy: Boolean,
)

/** 事件封闭集合：设花瓣层数 / 设墨淡 / 复位；钳制、糊片与幂等规则收口在 [InklotusHost]。 */
sealed interface InklotusEvent {

    /** 设花瓣层数；越界钳到 [1,9]，计 clamped（判据①）。 */
    data class SetLayers(val n: Int) : InklotusEvent

    /** 设墨淡（0 浓 ~ 1 淡）；越界钳到 [0,1]，计 clamped（判据②）。 */
    data class SetLightness(val v: Float) : InklotusEvent

    /** 复位到未设花瓣层数态；累计统计不清零。 */
    data object Reset : InklotusEvent
}

/** 本包内收口标记：常规接受 / 层数或墨淡钳制 / 糊片触发 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class InklotusMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 花瓣层数或墨淡越界被钳回。 */
    CLAMPED,

    /** 触发糊片判定（layering < 0.25）。 */
    MUSHY,

    /** 连续相同 (petalLayers, inkLightness)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 输入含非有限浮点，状态机进 Failed。 */
    FAILED_INPUT,
}

/** 宿主四态：Ready / Degraded（有 clamped / mushy）/ Empty（未设花瓣层数）/ Failed。 */
enum class InklotusStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
