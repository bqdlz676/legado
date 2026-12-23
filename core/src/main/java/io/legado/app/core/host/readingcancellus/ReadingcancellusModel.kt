package io.legado.app.core.host.readingcancellus

/**
 * 栏格（cancellus）纯数据模型（为什么这样做：把格数、透光率折算成隔噪清晰度与是否憋闷的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有构件 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 栏格规格（不可变，外部只读）。
 *
 * @property cells 格数，钳到 [1, 12]（判据①）。
 * @property lightPct 透光率（百分比），钳到 [0, 100]（判据②）。
 */
data class CancellusSpec(
    val cells: Int,
    val lightPct: Int,
)

/**
 * 栏格状态快照（不可变，外部只读）。
 *
 * @property spec 当前栏格规格；未设格数时格数取下限哨兵、透光率取 0，不做 null 兜底。
 * @property clarity 隔噪清晰度归一值，按判据③折算并钳到 [0, 1]。
 * @property stuffy 清晰度严格小于 0.3 时判为憋闷（判据④）。
 */
data class CancellusState(
    val spec: CancellusSpec,
    val clarity: Float,
    val stuffy: Boolean,
)

/** 事件封闭集合：栏格侧发动作，格数 / 透光率规则收口在 [ReadingcancellusHost]。 */
sealed interface CancellusEvent {

    /** 设格数；越界钳到 [1, 12]，连续同格数同透光幂等（判据①⑤）。 */
    data class SetCells(val n: Int) : CancellusEvent

    /** 设透光率（百分比）；越界钳到 [0, 100]，连续同透光同格数幂等（判据②⑤）。 */
    data class SetLight(val pct: Int) : CancellusEvent

    /** 复位到未设格数态；累计统计不清零。 */
    data object Reset : CancellusEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 憋闷 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingcancellusMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 格数 / 透光率越界被钳回区间。 */
    CLAMPED,

    /** 清晰度 < 0.3，栏格闭塞憋闷。 */
    STUFFY,

    /** 连续同格数同透光，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限输入进 Failed。 */
    INVALID,
}

/**
 * 宿主四态：[Ready] 规格齐备无降级；[Degraded] 越界钳制或憋闷；
 * [Empty] 未设格数；[Failed] 输入非法。
 */
enum class ReadingcancellusStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
