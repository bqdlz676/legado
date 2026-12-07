package io.legado.app.core.host.readingdiaeta3

/**
 * 起居套间（diaeta）纯数据模型。
 * 为什么这样做：把房数与庭院宽折算成幽居感与是否局促的不可变快照，幽居感折算与
 * 局促判定由 Host 归一后回填；适用条件：纯 JVM 调度层，不持有构件 / 平台类型，本包与
 * core/host 其他子包互不 import。类型名带 3 以避让已占用的 readingdiaeta 名位。
 */

/**
 * 起居套间规格（不可变，外部只读）。
 *
 * @property rooms 房数，钳到 [2, 10]，越界计 clamped（判据①）。
 * @property courtMm 庭院宽（毫米），钳到 [2000, 9000]，越界计 clamped（判据②）。
 */
data class Diaeta3Spec(
    val rooms: Int,
    val courtMm: Int,
)

/**
 * 起居套间状态快照（不可变，外部只读）。
 *
 * @property spec 当前套间规格；未设房数时为 Empty（判据⑥）。
 * @property retreat 幽居感 = min(1, 房数/10×0.4 + 庭院宽/9000×0.6)，钳到 [0,1]（判据③）。
 * @property cramped 是否局促；庭院宽严格小于 3000mm 时为 true（判据④）。
 */
data class Diaeta3State(
    val spec: Diaeta3Spec,
    val retreat: Float,
    val cramped: Boolean,
)

/** 事件封闭集合：设房数 / 设庭院宽 / 复位；钳制、局促与幂等规则收口在 [ReadingDiaeta3Host]。 */
sealed interface Readingdiaeta3Event {

    /** 设房数；钳到 [2, 10]，越界计 clamped（判据①）。 */
    data class SetRooms(val n: Int) : Readingdiaeta3Event

    /** 设庭院宽（毫米）；钳到 [2000, 9000]，越界计 clamped（判据②）。 */
    data class SetCourt(val mm: Int) : Readingdiaeta3Event

    /** 复位到未设房数态；累计统计不清零。 */
    data object Reset : Readingdiaeta3Event
}

/** 本包内收口标记：常规接受 / 房数或庭院宽钳制 / 局促触发 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class Readingdiaeta3Mark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 房数或庭院宽越界被钳回区间。 */
    CLAMPED,

    /** 庭院宽严格小于 3000mm，判为局促。 */
    CRAMPED,

    /** 连续相同 (rooms, courtMm)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / cramped）/ Empty（未设房数）/ Failed。 */
enum class Readingdiaeta3Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
