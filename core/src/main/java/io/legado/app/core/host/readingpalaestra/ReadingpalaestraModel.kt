package io.legado.app.core.host.readingpalaestra

/**
 * 阅读练身院（palaestra）纯数据模型（为什么这样做：把跑道圈长与看台层数折算成观演张力与是否曝晒的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 练身院规格（不可变，外部只读）。
 *
 * @property trackLengthM 跑道圈长（m），钳到 [60, 400]（判据①）。
 * @property terraceTiers 看台层数，钳到 [1, 10]（判据②）。
 */
data class PalaestraSpec(
    val trackLengthM: Int,
    val terraceTiers: Int,
)

/**
 * 练身院状态快照（不可变，外部只读）。
 *
 * @property spec 当前练身院规格；未设跑道时圈长恒 0、层数恒 0（判据⑥ Empty 口径）。
 * @property tension 观演张力归一值，钳到 [0, 1]（判据③）。
 * @property sunbaked 看台层数严格大于 6 判为曝晒（判据④）。
 */
data class PalaestraState(
    val spec: PalaestraSpec,
    val tension: Float,
    val sunbaked: Boolean,
)

/** 事件封闭集合：练身院发动作，观演规则收口在 [ReadingpalaestraHost]。 */
sealed interface ReadingpalaestraEvent {

    /** 设跑道圈长；越界钳到 [60, 400]，连同跑道同层数幂等（判据①⑤）。 */
    data class SetTrack(val meters: Int) : ReadingpalaestraEvent

    /** 报看台层数；越界钳到 [1, 10]，连同层数同跑道幂等（判据②⑤）。 */
    data class SetTerraces(val tiers: Int) : ReadingpalaestraEvent

    /** 复位到未设跑道态；累计统计不清零。 */
    data object Reset : ReadingpalaestraEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 曝晒 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingpalaestraMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 圈长或层数越界被钳回。 */
    CLAMPED,

    /** 看台过高，场地判曝晒。 */
    SUNBAKED,

    /** 连同跑道同层数，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限输入进 Failed（预留收口；本包字段恒为 Int，公共事件不可达）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / sunbaked）/ Empty（未设跑道）/ Failed。 */
enum class ReadingpalaestraStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
