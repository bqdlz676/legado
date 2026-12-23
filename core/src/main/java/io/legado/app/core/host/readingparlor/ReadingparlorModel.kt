package io.legado.app.core.host.readingparlor

/**
 * 阅读起居室纯数据模型（为什么这样做：把沙发距与书墙比折算成久坐舒适度与是否局促的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有房间 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 起居室规格（不可变，外部只读）。
 *
 * @property seatingDistanceDp 沙发距（dp），钳到 [400, 2000]（判据①）。
 * @property bookWallRatio 书墙占比，钳到 [0, 1]（判据②）。
 */
data class ParlorSpec(
    val seatingDistanceDp: Float,
    val bookWallRatio: Float,
)

/**
 * 起居室状态快照（不可变，外部只读）。
 *
 * @property spec 当前起居室规格；未设座距时座距恒下限 400、书墙比恒 0（判据⑥ Empty 口径）。
 * @property cosiness 久坐舒适度，按判据③折算并钳到 [0, 1]。
 * @property cramped 舒适度 < 0.25 判为局促（判据④）。
 */
data class ParlorState(
    val spec: ParlorSpec,
    val cosiness: Float,
    val cramped: Boolean,
)

/** 事件封闭集合：起居室发动作，座距 / 书墙比规则收口在 [ReadingparlorHost]。 */
sealed interface ReadingparlorEvent {

    /** 设沙发距（dp）；越界钳到 [400, 2000]，连续同距同比幂等（判据①⑤）。 */
    data class SetDistance(val d: Float) : ReadingparlorEvent

    /** 设书墙占比；越界钳到 [0, 1]，连续同比同距幂等（判据②⑤）。 */
    data class SetWall(val r: Float) : ReadingparlorEvent

    /** 复位到未设座距态；累计统计不清零。 */
    data object Reset : ReadingparlorEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 局促 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingparlorMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 座距或书墙比越界被钳回区间。 */
    CLAMPED,

    /** 舒适度 < 0.25，判为局促。 */
    CRAMPED,

    /** 连续同距同比，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / cramped）/ Empty（未设座距）/ Failed。 */
enum class ReadingparlorStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
