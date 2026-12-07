package io.legado.app.core.host.shelfperibolos2

/**
 * 围院（peribolos2）纯数据模型。
 * 为什么这样做：把墙数与院深收口成不可变快照，围合感与敞口判定由 Host 归一后回填；
 * 适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与 core/host 其他子包互不 import。
 * （`shelfperibolos` 旧包已占，类型名带 2 后缀避让。）
 */

/**
 * 围院规格（不可变，外部只读）。
 *
 * @property walls 墙数，钳到 [2, 12]，越界计 clamped（判据①）。
 * @property courtMm 院深 mm，钳到 [1000, 5000]，越界计 clamped（判据②）。
 */
data class Peribolos2Spec(
    val walls: Int,
    val courtMm: Int,
)

/**
 * 围院状态快照（不可变，外部只读）。
 *
 * @property spec 当前墙数与院深；未设墙数时为 Empty（判据⑥）。
 * @property enclosure 围合感 = min(1, 墙数/12×0.5 + 院深/5000×0.5)，钳到 [0,1]（判据③）。
 * @property open 是否敞口；院深严格大于 4200 时为 true，计 open（判据④）。
 */
data class Peribolos2State(
    val spec: Peribolos2Spec,
    val enclosure: Float,
    val open: Boolean,
)

/** 事件封闭集合：设墙数 / 设院深 / 复位；钳制、敞口与幂等规则收口在 [ShelfPeribolos2Host]。 */
sealed interface Shelfperibolos2Event {

    /** 设墙数；钳到 [2, 12]，越界计 clamped（判据①）。 */
    data class SetWalls(val n: Int) : Shelfperibolos2Event

    /** 设院深 mm；钳到 [1000, 5000]，越界计 clamped（判据②）。 */
    data class SetCourt(val mm: Int) : Shelfperibolos2Event

    /** 复位到未设墙数态；累计统计不清零。 */
    data object Reset : Shelfperibolos2Event
}

/** 本包内收口标记：常规接受 / 墙数或院深钳制 / 敞口触发 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class ShelfPeribolos2Mark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 墙数或院深越界被钳回区间。 */
    CLAMPED,

    /** 院深严格大于 4200，围院敞口。 */
    OPEN,

    /** 连续相同 (walls, courtMm)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed（本包入参均为 Int，此分支不可达，仅随标记契约保留）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / open）/ Empty（未设墙数）/ Failed。 */
enum class ShelfPeribolos2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
