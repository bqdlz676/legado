package io.legado.app.core.host.readingexedra

/**
 * 阅读半圆座谈室纯数据模型（为什么这样做：把座位数与壁龛进深折算成交谈私密度与是否串音的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 座谈室规格（不可变，外部只读）。
 *
 * @property seatCount 座位数，钳到 [2, 24]，越界计 clamped（判据①）。
 * @property alcoveDepthMm 壁龛进深（毫米），钳到 [300, 3000]，越界计 clamped（判据②）。
 */
data class ExedraSpec(
    val seatCount: Int,
    val alcoveDepthMm: Int,
)

/**
 * 座谈室状态快照（不可变，外部只读）。
 *
 * @property spec 当前座谈室规格；未设座位时座位恒下限、进深恒下限（判据⑥ Empty 口径）。
 * @property privacy 交谈私密度 = min(1, 座位/24×0.4 + 进深/3000×0.6)，钳到 [0, 1]（判据③）。
 * @property crosstalk 壁龛进深 < 500mm 时为 true，计 crosstalk（判据④）。
 */
data class ExedraState(
    val spec: ExedraSpec,
    val privacy: Float,
    val crosstalk: Boolean,
)

/** 事件封闭集合：座谈室发动作，座位数 / 进深钳制与串音判定规则收口在 [ReadingexedraHost]。 */
sealed interface ReadingexedraEvent {

    /** 设座位数；越界钳到 [2, 24]，连续同座位同进深幂等（判据①⑤）。 */
    data class SetSeats(val n: Int) : ReadingexedraEvent

    /** 设壁龛进深（毫米）；越界钳到 [300, 3000]，连续同进深同座位幂等（判据②⑤）。 */
    data class SetDepth(val v: Int) : ReadingexedraEvent

    /** 复位到未设座位态；累计统计不清零。 */
    data object Reset : ReadingexedraEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 座谈串音 / 同参幂等 / 空态或 Failed 拒入 / 非有限输入。 */
enum class ReadingexedraMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 座位数或进深越界被钳回区间。 */
    CLAMPED,

    /** 壁龛进深低于串音闸门，座谈串音。 */
    CROSSTALK,

    /** 连续同座位同进深，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限输入进 Failed（预留收口：本包输入恒为 Int，当前无触发路径）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / crosstalk）/ Empty（未设座位）/ Failed。 */
enum class ReadingexedraStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
