package io.legado.app.core.host.readingschola

/**
 * 学园纯数据模型（为什么这样做：把讲席数与洒扫轮次折算成研读秩序度与是否嘈杂的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 学园规格（不可变，外部只读）。
 *
 * @property lecterns 讲席数，钳到 [1, 60]（判据①）。
 * @property sweepingRounds 洒扫轮次，钳到 [0, 12]（判据②）。
 */
data class ScholaSpec(
    val lecterns: Int,
    val sweepingRounds: Int,
)

/**
 * 学园状态快照（不可变，外部只读）。
 *
 * @property spec 当前学园规格；未设讲席时数恒 1、轮次恒 0（判据⑥ Empty 口径）。
 * @property order 研读秩序归一值，钳到 [0, 1]（判据③）。
 * @property noisy 讲席数严格大于 45 时判嘈杂（判据④）。
 */
data class ScholaState(
    val spec: ScholaSpec,
    val order: Float,
    val noisy: Boolean,
)

/** 事件封闭集合：学园发动作，研读规则收口在 [ReadingscholaHost]。 */
sealed interface ReadingscholaEvent {

    /** 设讲席数；越界钳到 [1, 60]，连续同席同轮幂等（判据①⑤）。 */
    data class SetLecterns(val n: Int) : ReadingscholaEvent

    /** 设洒扫轮次；越界钳到 [0, 12]，连续同轮同席幂等（判据②⑤）。 */
    data class SetSweeps(val r: Int) : ReadingscholaEvent

    /** 复位到未设讲席态；累计统计不清零。 */
    data object Reset : ReadingscholaEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 嘈杂 / 同参幂等 / 空态拒入 / 非有限输入进 Failed（预留）。 */
enum class ReadingscholaMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 讲席数或轮次越界被钳回。 */
    CLAMPED,

    /** 讲席数落嘈杂闸门以内，学园判嘈杂。 */
    NOISY,

    /** 连续同席同轮，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed（本包预留收口，当前公共事件不可达）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / noisy）/ Empty（未设讲席）/ Failed。 */
enum class ReadingscholaStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
