package io.legado.app.core.host.readingplinth

/**
 * 读台座纯数据模型（为什么这样做：把支架倾角与书厚收口成不可变快照，重心偏移与
 * 配重判定由 Host 归一后回填；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，
 * 本包与 core/host 其他子包互不 import）。
 */

/**
 * 读台座规格（不可变，外部只读）。
 *
 * @property tiltDeg 支架倾角（度），钳到 [0,60]，越界计 clamped（判据①）。
 * @property bookThickMm 书厚（毫米），钳到 [3,80]，越界计 clamped（判据②）。
 */
data class PlinthSpec(
    val tiltDeg: Float,
    val bookThickMm: Float,
)

/**
 * 读台座状态快照（不可变，外部只读）。
 *
 * @property spec 当前倾角与书厚；未设倾角时为 Empty（判据⑥）。
 * @property centerShift 重心偏移 = (书厚/80) × (倾角/60) × 1.6，钳到 [0,1.6]（判据③）。
 * @property needWeight 是否需配重；centerShift >1.0 时为 true（判据④）。
 */
data class PlinthState(
    val spec: PlinthSpec,
    val centerShift: Float,
    val needWeight: Boolean,
)

/** 事件封闭集合：设倾角 / 设书厚 / 复位；钳制、配重与幂等规则收口在 [ReadingplinthHost]。 */
sealed interface ReadingplinthEvent {

    /** 设支架倾角（度）；越界钳到 [0,60]，计 clamped（判据①）。 */
    data class SetTilt(val deg: Float) : ReadingplinthEvent

    /** 设书厚（毫米）；越界钳到 [3,80]，计 clamped（判据②）。 */
    data class SetThick(val mm: Float) : ReadingplinthEvent

    /** 复位到未设倾角态；累计统计不清零。 */
    data object Reset : ReadingplinthEvent
}

/** 本包内收口标记：常规接受 / 倾角或书厚钳制 / 配重触发 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class ReadingplinthMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 倾角或书厚越界被钳回。 */
    CLAMPED,

    /** 触发配重判定（centerShift >1.0）。 */
    NEED_WEIGHT,

    /** 连续相同 (tiltDeg, bookThickMm)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 输入含非有限浮点，状态机进 Failed。 */
    FAILED_INPUT,
}

/** 宿主四态：Ready / Degraded（有 clamped / needWeight）/ Empty（未设倾角）/ Failed。 */
enum class ReadingplinthStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
