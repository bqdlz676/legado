package io.legado.app.core.host.readingscriptorium3

/**
 * 缮写室（scriptorium3）纯数据模型。
 * 为什么这样做：把案数与窗宽收口成不可变快照，明亮感与昏暗判定由 Host 归一后回填；
 * 适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与 core/host 其他子包互不 import。
 * （`readingscriptorium` / `readingscriptorium2` 旧包已占，类型名带 3 后缀避让。）
 */

/**
 * 缮写室规格（不可变，外部只读）。
 *
 * @property desks 案数，钳到 [2, 12]，越界计 clamped（判据①）。
 * @property windowMm 窗宽 mm，钳到 [600, 3600]，越界计 clamped（判据②）。
 */
data class Scriptorium3Spec(
    val desks: Int,
    val windowMm: Int,
)

/**
 * 缮写室状态快照（不可变，外部只读）。
 *
 * @property spec 当前案数与窗宽；未设案数时为 Empty（判据⑥）。
 * @property clarity 明亮感 = min(1, 案数/12×0.4 + 窗宽/3600×0.6)，钳到 [0,1]（判据③）。
 * @property dim 是否昏暗；窗宽严格小于 1000 时为 true，计 dim（判据④）。
 */
data class Scriptorium3State(
    val spec: Scriptorium3Spec,
    val clarity: Float,
    val dim: Boolean,
)

/** 事件封闭集合：设案数 / 设窗宽 / 复位；钳制、昏暗与幂等规则收口在 [ReadingScriptorium3Host]。 */
sealed interface Readingscriptorium3Event {

    /** 设案数；钳到 [2, 12]，越界计 clamped（判据①）。 */
    data class SetDesks(val n: Int) : Readingscriptorium3Event

    /** 设窗宽 mm；钳到 [600, 3600]，越界计 clamped（判据②）。 */
    data class SetWindow(val mm: Int) : Readingscriptorium3Event

    /** 复位到未设案数态；累计统计不清零。 */
    data object Reset : Readingscriptorium3Event
}

/** 本包内收口标记：常规接受 / 案数或窗宽钳制 / 昏暗触发 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class ReadingScriptorium3Mark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 案数或窗宽越界被钳回区间。 */
    CLAMPED,

    /** 窗宽严格小于 1000，缮写室昏暗。 */
    DIM,

    /** 连续相同 (desks, windowMm)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed（本包入参均为 Int，此分支不可达，仅随标记契约保留）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / dim）/ Empty（未设案数）/ Failed。 */
enum class ReadingScriptorium3Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
