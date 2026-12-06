package io.legado.app.core.host.readingloggia

/**
 * 阅读凉廊纯数据模型（为什么这样做：把廊开间与檐出挑归一后的雨天可用度、
 * 飘雨判定收口成不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，
 * 本包与其他 host 子包互不 import）。
 */

/**
 * 凉廊规格（不可变，外部只读）。
 *
 * @property bayWidthDp 廊开间宽（dp），钳到 [300, 1200]（判据①）。
 * @property eaveOverhangDp 檐出挑（dp），钳到 [0, 500]（判据②）。
 */
data class LoggiaSpec(
    val bayWidthDp: Float,
    val eaveOverhangDp: Float,
)

/**
 * 凉廊状态快照（不可变，外部只读）。
 *
 * @property spec 当前凉廊规格；未设开间时宽取下限、出挑取下限（判据⑥ Empty）。
 * @property rainReady 雨天可用度归一值，钳到 [0, 1]（判据③）。
 * @property splashed 是否飘雨；可用度 < 0.3 为 true（判据④）。
 */
data class LoggiaState(
    val spec: LoggiaSpec,
    val rainReady: Float,
    val splashed: Boolean,
)

/** 事件封闭集合：排版侧发动作，凉廊规则收口在 [ReadingloggiaHost]。 */
sealed interface ReadingloggiaEvent {

    /** 设廊开间；越界钳到 [300, 1200]，同开间同出挑幂等（判据①⑤）。 */
    data class SetBay(val w: Float) : ReadingloggiaEvent

    /** 设檐出挑；越界钳到 [0, 500]，同开间同出挑幂等（判据②⑤）。 */
    data class SetEave(val o: Float) : ReadingloggiaEvent

    /** 复位到无开间态；累计统计不清零。 */
    data object Reset : ReadingloggiaEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 飘雨 / 同参幂等 / 拒入 / 非有限输入进 Failed。 */
enum class LoggiaMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 开间或出挑越界被钳回。 */
    CLAMPED,

    /** 可用度低于阈值，凉廊飘雨。 */
    SPLASHED,

    /** 连续同开间同出挑，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / splashed）/ Empty（未设开间）/ Failed。 */
enum class LoggiaStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
