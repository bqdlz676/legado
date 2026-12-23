package io.legado.app.core.host.readingclerestory

/**
 * 阅读高侧窗纯数据模型（为什么这样做：把窗带高与窗带长折算成顶部采光与是否眩目的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 高侧窗规格（不可变，外部只读）。
 *
 * @property bandHeightDp 窗带高（dp），钳到 [100, 800]，越界计 clamped（判据①）。
 * @property bandLengthDp 窗带长（dp），钳到 [400, 2400]，越界计 clamped（判据②）。
 */
data class ClerestorySpec(
    val bandHeightDp: Float,
    val bandLengthDp: Float,
)

/**
 * 高侧窗状态快照（不可变，外部只读）。
 *
 * @property spec 当前窗带规格；未设窗带高时高恒 0、长恒 400（判据⑥ Empty 口径）。
 * @property topLight 顶部采光 = min(1, 窗带高/800 × 0.5 + 窗带长/2400 × 0.5)，钳到 [0, 1]（判据③）。
 * @property glaring 窗带高 > 600 且窗带长 > 2000 时为 true，计 glaring（判据④）。
 */
data class ClerestoryState(
    val spec: ClerestorySpec,
    val topLight: Float,
    val glaring: Boolean,
)

/** 事件封闭集合：排版侧发动作，窗带高 / 长钳制与眩目判定规则收口在 [ReadingclerestoryHost]。 */
sealed interface ReadingclerestoryEvent {

    /** 设窗带高（dp）；越界钳到 [100, 800]，连续同高同长幂等（判据①⑤）。 */
    data class SetHeight(val h: Float) : ReadingclerestoryEvent

    /** 设窗带长（dp）；越界钳到 [400, 2400]，连续同高同长幂等（判据②⑤）。 */
    data class SetLength(val l: Float) : ReadingclerestoryEvent

    /** 复位到未设窗带高态；累计统计不清零。 */
    data object Reset : ReadingclerestoryEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 眩目 / 重复幂等 / 空态或 Failed 拒入 / 非有限输入进 Failed。 */
enum class ReadingclerestoryMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 窗带高或窗带长越界被钳回区间。 */
    CLAMPED,

    /** 窗带高与长双超闸门，顶部采光眩目。 */
    GLARING,

    /** 连续同高同长，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / glaring）/ Empty（未设窗带高）/ Failed。 */
enum class ReadingclerestoryStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
