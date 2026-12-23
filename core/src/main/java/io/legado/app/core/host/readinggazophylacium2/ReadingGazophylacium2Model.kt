package io.legado.app.core.host.readinggazophylacium2

/**
 * 宝库（gazophylacium2）纯数据模型。
 * 为什么这样做：把柜数与过道宽收口成不可变快照，珍藏感与封塞判定由
 * Host 归一后回填；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与
 * core/host 其他子包互不 import。（`readinggazophylacium` 旧包已占，类型名带 2 后缀避让。）
 */

/**
 * 宝库规格（不可变，外部只读）。
 *
 * @property chests 柜数，钳到 [1, 9]，越界计 clamped（判据①）。
 * @property aisleMm 过道宽（毫米），钳到 [700, 2000]，越界计 clamped（判据②）。
 */
data class Gazophylacium2Spec(
    val chests: Int,
    val aisleMm: Int,
)

/**
 * 宝库状态快照（不可变，外部只读）。
 *
 * @property spec 当前柜数与过道宽；未设柜数时为 Empty（判据⑥）。
 * @property hoard 珍藏感 = min(1, 柜数/9×0.5 + 过道宽/2000×0.5)，钳到 [0,1]（判据③）。
 * @property sealed 是否封塞；过道宽严格小于 850 时为 true（判据④）。
 */
data class Gazophylacium2State(
    val spec: Gazophylacium2Spec,
    val hoard: Float,
    val sealed: Boolean,
)

/** 事件封闭集合：设柜数 / 设过道宽 / 复位；钳制、封塞与幂等规则收口在 [ReadingGazophylacium2Host]。 */
sealed interface Readinggazophylacium2Event {

    /** 设柜数；钳到 [1, 9]，越界计 clamped（判据①）。 */
    data class SetChests(val n: Int) : Readinggazophylacium2Event

    /** 设过道宽（毫米）；钳到 [700, 2000]，未设柜数时被拒（判据②⑤）。 */
    data class SetAisle(val mm: Int) : Readinggazophylacium2Event

    /** 复位到未设柜数态；累计统计不清零。 */
    data object Reset : Readinggazophylacium2Event
}

/** 本包内收口标记：常规接受 / 柜数或过道宽钳制 / 封塞触发 / 连续相同幂等 / 拒入 / 非法输入（纯 Int 路径不可达）。 */
enum class Readinggazophylacium2Mark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 柜数或过道宽越界被钳回区间。 */
    CLAMPED,

    /** 过道宽严格小于 850，宝库封塞。 */
    SEALED,

    /** 连续相同 (柜数, 过道宽)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非法输入落 Failed；本包纯 Int 入参，此标记不可达。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / sealed）/ Empty（未设柜数）/ Failed。 */
enum class Readinggazophylacium2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
