package io.legado.app.core.host.readingfauces

/**
 * 阅读门厅过道纯数据模型（为什么这样做：把门廊进深与侧龛数折算成入室过渡指数与是否拥堵的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有过道 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 门厅过道规格（不可变，外部只读）。
 *
 * @property passageDepthMm 门廊进深（毫米），钳到 [600, 6000]（判据①）。
 * @property sideNicheCount 侧龛数，钳到 [0, 6]（判据②）。
 */
data class FaucesSpec(
    val passageDepthMm: Int,
    val sideNicheCount: Int,
)

/**
 * 门厅过道状态快照（不可变，外部只读）。
 *
 * @property spec 当前过道规格；未设进深时进深恒 600、侧龛恒 0（判据⑥ Empty 口径）。
 * @property transition 入室过渡指数，按判据③折算并钳到 [0, 1]。
 * @property congested 侧龛数严格大于 4 时判为拥堵（判据④）。
 */
data class FaucesState(
    val spec: FaucesSpec,
    val transition: Float,
    val congested: Boolean,
)

/** 事件封闭集合：过道发动作，进深 / 侧龛规则收口在 [ReadingfaucesHost]。 */
sealed interface ReadingfaucesEvent {

    /** 设门廊进深（毫米）；越界钳到 [600, 6000]，连续同进深同侧龛幂等（判据①⑤）。 */
    data class SetDepth(val n: Int) : ReadingfaucesEvent

    /** 设侧龛数；越界钳到 [0, 6]，连续同进深同侧龛幂等（判据②⑤）。 */
    data class SetNiches(val n: Int) : ReadingfaucesEvent

    /** 复位到未设进深态；累计统计不清零。 */
    data object Reset : ReadingfaucesEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 拥堵 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingfaucesMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 进深或侧龛数越界被钳回区间。 */
    CLAMPED,

    /** 侧龛数 > 4，判为拥堵。 */
    CONGESTED,

    /** 连续同进深同侧龛，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed（本包字段恒 Int，当前公共事件不可达，预留收口）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / congested）/ Empty（未设进深）/ Failed。 */
enum class ReadingfaucesStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
