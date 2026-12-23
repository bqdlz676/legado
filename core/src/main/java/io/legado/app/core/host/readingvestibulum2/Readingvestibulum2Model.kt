package io.legado.app.core.host.readingvestibulum2

/**
 * 前庭（vestibulum）纯数据模型（为什么这样做：把进深、门宽与折算出的过渡感 / 是否狭窄收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 * 类型前缀带 2：readingvestibulum 已占用，本包为第二版。
 */

/**
 * 前庭规格（不可变，外部只读）。
 *
 * @property depthMm 进深（毫米），钳到 [600, 4000]，越界计 clamped（判据①）。
 * @property openingMm 门宽（毫米），钳到 [400, 2400]，越界计 clamped（判据②）。
 */
data class Vestibulum2Spec(
    val depthMm: Int,
    val openingMm: Int,
)

/**
 * 前庭状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property threshold 过渡感 = 进深/4000×0.5 + 门宽/2400×0.5，取 min(1) 后钳到 [0,1]（判据③）。
 * @property narrow 是否狭窄；门宽 < 700 时 narrow=true，计 narrow（判据④）。
 */
data class Vestibulum2State(
    val spec: Vestibulum2Spec,
    val threshold: Float,
    val narrow: Boolean,
)

/** 事件封闭集合：前庭侧发动作，钳制、狭窄与幂等校验规则收口在 [Readingvestibulum2Host]。 */
sealed interface Readingvestibulum2Event {

    /** 设进深（毫米）；钳到 [600, 4000]，越界计 clamped（判据①）。 */
    data class SetDepth(val mm: Int) : Readingvestibulum2Event

    /** 设门宽（毫米）；钳到 [400, 2400]，越界计 clamped（判据②）。 */
    data class SetOpening(val mm: Int) : Readingvestibulum2Event

    /** 复位到未设进深态；累计统计不清零。 */
    data object Reset : Readingvestibulum2Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 狭窄 / 同值幂等 / 被拒 / 非法输入。 */
enum class Readingvestibulum2Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 进深或门宽越界被钳回区间。 */
    CLAMPED,

    /** 门宽 < 700，前庭通行狭窄。 */
    NARROW,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设进深 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed（本包入参为 Int，分支契约对齐保留，运行期不可达）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / narrow）/ Empty（未设进深）/ Failed。 */
enum class Readingvestibulum2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
