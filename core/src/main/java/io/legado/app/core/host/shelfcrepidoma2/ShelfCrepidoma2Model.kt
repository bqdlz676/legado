package io.legado.app.core.host.shelfcrepidoma2

/**
 * 台基座（crepidoma2）纯数据模型。
 * 为什么这样做：把台阶级数与台座宽收口成不可变快照，基座感与埋没判定由
 * Host 归一后回填；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与
 * core/host 其他子包互不 import。（`shelfcrepidoma` 旧包已占，类型名带 2 后缀避让。）
 */

/**
 * 台基规格（不可变，外部只读）。
 *
 * @property steps 台阶级数，钳到 [1, 7]，越界计 clamped（判据①）。
 * @property platformMm 台座宽（毫米），钳到 [150, 900]，越界计 clamped（判据②）。
 */
data class Crepidoma2Spec(
    val steps: Int,
    val platformMm: Int,
)

/**
 * 台基状态快照（不可变，外部只读）。
 *
 * @property spec 当前台阶级数与台座宽；未设级数时为 Empty（判据⑥）。
 * @property podium 基座感 = min(1, 级数/7×0.45 + 台座宽/900×0.55)，钳到 [0,1]（判据③）。
 * @property buried 是否埋没；台座宽严格小于 250 时为 true（判据④）。
 */
data class Crepidoma2State(
    val spec: Crepidoma2Spec,
    val podium: Float,
    val buried: Boolean,
)

/** 事件封闭集合：设级数 / 设台座宽 / 复位；钳制、埋没与幂等规则收口在 [ShelfCrepidoma2Host]。 */
sealed interface Shelfcrepidoma2Event {

    /** 设台阶级数；钳到 [1, 7]，越界计 clamped（判据①）。 */
    data class SetSteps(val n: Int) : Shelfcrepidoma2Event

    /** 设台座宽（毫米）；钳到 [150, 900]，未设级数时被拒（判据②⑤）。 */
    data class SetPlatform(val mm: Int) : Shelfcrepidoma2Event

    /** 复位到未设级数态；累计统计不清零。 */
    data object Reset : Shelfcrepidoma2Event
}

/** 本包内收口标记：常规接受 / 级数或台座宽钳制 / 埋没触发 / 连续相同幂等 / 拒入 / 非法输入（纯 Int 路径不可达）。 */
enum class Shelfcrepidoma2Mark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 级数或台座宽越界被钳回区间。 */
    CLAMPED,

    /** 台座宽严格小于 250，台基被埋没。 */
    BURIED,

    /** 连续相同 (级数, 台座宽)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非法输入落 Failed；本包纯 Int 入参，此标记不可达。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / buried）/ Empty（未设级数）/ Failed。 */
enum class Shelfcrepidoma2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
