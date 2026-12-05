package io.legado.app.core.host.shelfcarrel

/**
 * 书架阅览格纯数据模型（为什么这样做：把格宽与桌面深归一后的可用度、是否过窄判定收口成
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 阅览格规格（不可变，外部只读）。
 *
 * @property cellWidthDp 格宽 dp，钳到 [600, 1600]（判据①）。
 * @property deskDepthDp 桌面深 dp，钳到 [350, 900]（判据②）。
 */
data class CarrelSpec(
    val cellWidthDp: Float,
    val deskDepthDp: Float,
)

/**
 * 阅览格状态快照（不可变，外部只读）。
 *
 * @property spec 当前阅览格规格；未设格宽时格宽取下限、桌深取下限（判据⑥ Empty）。
 * @property usable 可用度归一值，钳到 [0, 1]（判据③）。
 * @property tooNarrow 是否过窄；usable < 0.45 为 true（判据④）。
 */
data class CarrelState(
    val spec: CarrelSpec,
    val usable: Float,
    val tooNarrow: Boolean,
)

/** 事件封闭集合：书架侧发动作，阅览格规则收口在 [ShelfcarrelHost]。 */
sealed interface ShelfcarrelEvent {

    /** 设格宽；越界钳到 [600, 1600]，连续同宽同深幂等（判据①⑤）。 */
    data class SetCell(val w: Float) : ShelfcarrelEvent

    /** 设桌面深；越界钳到 [350, 900]，连续同宽同深幂等（判据②⑤）。 */
    data class SetDesk(val d: Float) : ShelfcarrelEvent

    /** 复位到无格宽态；累计统计不清零。 */
    data object Reset : ShelfcarrelEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 过窄 / 同参幂等 / 拒入 / 非有限输入进 Failed。 */
enum class ShelfcarrelMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 格宽或桌深越界被钳回。 */
    CLAMPED,

    /** 可用度低于阈值，已判过窄。 */
    TOO_NARROW,

    /** 连续同宽同深，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / tooNarrow）/ Empty（未设格宽）/ Failed。 */
enum class ShelfcarrelStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
