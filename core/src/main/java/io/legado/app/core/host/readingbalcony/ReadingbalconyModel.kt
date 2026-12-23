package io.legado.app.core.host.readingbalcony

/**
 * 阅读阳台纯数据模型（为什么这样做：把出挑深度与栏高收口成不可变快照，采光量折算与
 * 安全判定由 Host 归一后回填；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与
 * core/host 其他子包互不 import）。
 */

/**
 * 阅读阳台规格（不可变，外部只读）。
 *
 * @property cantileverDp 出挑深度（dp），钳到 [0,800]，越界计 clamped（判据①）。
 * @property railHeightDp 栏高（dp），钳到 [0,400]，越界计 clamped（判据②）。
 */
data class BalconySpec(
    val cantileverDp: Float,
    val railHeightDp: Float,
)

/**
 * 阅读阳台状态快照（不可变，外部只读）。
 *
 * @property spec 当前出挑深度与栏高；未设出挑时为 Empty（判据⑥）。
 * @property daylight 采光量 = min(1, 出挑深度/800)，钳到 [0,1]（判据③）。
 * @property unsafe 是否不安全；railHeightDp < 100 时为 true（判据④）。
 */
data class BalconyState(
    val spec: BalconySpec,
    val daylight: Float,
    val unsafe: Boolean,
)

/** 事件封闭集合：设出挑深度 / 设栏高 / 复位；钳制、安全与幂等规则收口在 [ReadingbalconyHost]。 */
sealed interface ReadingbalconyEvent {

    /** 设出挑深度（dp）；越界钳到 [0,800]，计 clamped（判据①）。 */
    data class SetCantilever(val dp: Float) : ReadingbalconyEvent

    /** 设栏高（dp）；越界钳到 [0,400]，计 clamped（判据②）。 */
    data class SetRail(val dp: Float) : ReadingbalconyEvent

    /** 复位到未设出挑态；累计统计不清零。 */
    data object Reset : ReadingbalconyEvent
}

/** 本包内收口标记：常规接受 / 出挑或栏高钳制 / 不安全触发 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class ReadingbalconyMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 出挑深度或栏高越界被钳回。 */
    CLAMPED,

    /** 触发不安全判定（railHeightDp < 100）。 */
    UNSAFE,

    /** 连续相同 (cantileverDp, railHeightDp)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 输入含非有限浮点，状态机进 Failed。 */
    FAILED_INPUT,
}

/** 宿主四态：Ready / Degraded（有 clamped / unsafe）/ Empty（未设出挑）/ Failed。 */
enum class ReadingbalconyStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
