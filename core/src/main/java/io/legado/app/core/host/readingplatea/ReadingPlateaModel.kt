package io.legado.app.core.host.readingplatea

/**
 * 观众席前平场（platea）纯数据模型。
 * 为什么这样做：把场宽与起坡（毫米）收口成不可变快照，开阔度与下沉判定由 Host 归一后回填；
 * 适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与 core/host 其他子包互不 import。
 */

/**
 * 平场规格（不可变，外部只读）。
 *
 * @property widthMm 场宽毫米数，钳到 [800, 6000]，越界计 clamped（判据①）。
 * @property riseMm 起坡毫米数，钳到 [0, 400]，越界计 clamped（判据②）。
 */
data class PlateaSpec(
    val widthMm: Int,
    val riseMm: Int,
)

/**
 * 平场状态快照（不可变，外部只读）。
 *
 * @property spec 当前场宽与起坡；未设场宽时为 Empty（判据⑥）。
 * @property expanse 开阔度 = min(1, 场宽/6000×0.55 + 起坡/400×0.45)，钳到 [0,1]（判据③）。
 * @property sunken 是否下沉；起坡严格小于 30mm 时为 true（判据④）。
 */
data class PlateaState(
    val spec: PlateaSpec,
    val expanse: Float,
    val sunken: Boolean,
)

/** 事件封闭集合：设场宽 / 设起坡 / 复位；钳制、下沉与幂等规则收口在 [ReadingPlateaHost]。 */
sealed interface ReadingplateaEvent {

    /** 设场宽毫米数；钳到 [800, 6000]，越界计 clamped（判据①）。 */
    data class SetWidth(val mm: Int) : ReadingplateaEvent

    /** 设起坡毫米数；钳到 [0, 400]，越界计 clamped（判据②）。 */
    data class SetRise(val mm: Int) : ReadingplateaEvent

    /** 复位到未设场宽态；累计统计不清零。 */
    data object Reset : ReadingplateaEvent
}

/** 本包内收口标记：常规接受 / 场宽或起坡钳制 / 下沉触发 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class ReadingplateaMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 场宽或起坡越界被钳回区间。 */
    CLAMPED,

    /** 起坡严格小于 30mm，平场下沉。 */
    SUNKEN,

    /** 连续相同 (widthMm, riseMm)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 输入非法，状态机进 Failed（本包入参为 Int，此标记不可达）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / sunken）/ Empty（未设场宽）/ Failed。 */
enum class ReadingplateaStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
