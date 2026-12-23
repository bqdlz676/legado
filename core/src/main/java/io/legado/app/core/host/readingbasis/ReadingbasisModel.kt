package io.legado.app.core.host.readingbasis

/**
 * 台基（basis）纯数据模型。
 * 为什么这样做：把级数与基座宽（毫米）收口成不可变快照，稳重度与矮趴判定由
 * Host 归一后回填；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与
 * core/host 其他子包互不 import。
 */

/**
 * 台基规格（不可变，外部只读）。
 *
 * @property steps 级数，钳到 [1, 9]，越界计 clamped（判据①）。
 * @property plinthMm 基座宽毫米数，钳到 [200, 1500]，越界计 clamped（判据②）。
 */
data class BasisSpec(
    val steps: Int,
    val plinthMm: Int,
)

/**
 * 台基状态快照（不可变，外部只读）。
 *
 * @property spec 当前级数与基座宽；未设级数时为 Empty（判据⑥）。
 * @property stance 稳重度 = min(1, 级数/9×0.5 + 基座宽/1500×0.5)，钳到 [0,1]（判据③）。
 * @property squat 是否矮趴；基座宽严格大于 1200mm 时为 true（判据④）。
 */
data class BasisState(
    val spec: BasisSpec,
    val stance: Float,
    val squat: Boolean,
)

/** 事件封闭集合：设级数 / 设基座宽 / 复位；钳制、矮趴与幂等规则收口在 [ReadingbasisHost]。 */
sealed interface ReadingbasisEvent {

    /** 设级数；钳到 [1, 9]，越界计 clamped（判据①）。 */
    data class SetSteps(val n: Int) : ReadingbasisEvent

    /** 设基座宽毫米数；钳到 [200, 1500]，越界计 clamped（判据②）。 */
    data class SetPlinth(val mm: Int) : ReadingbasisEvent

    /** 复位到未设级数态；累计统计不清零。 */
    data object Reset : ReadingbasisEvent
}

/** 本包内收口标记：常规接受 / 级数或基座宽钳制 / 矮趴触发 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class ReadingbasisMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 级数或基座宽越界被钳回区间。 */
    CLAMPED,

    /** 基座宽严格大于 1200mm，台基矮趴。 */
    SQUAT,

    /** 连续相同 (steps, plinthMm)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 输入非法，状态机进 Failed（本包入参为 Int，此标记不可达）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / squat）/ Empty（未设级数）/ Failed。 */
enum class ReadingbasisStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
