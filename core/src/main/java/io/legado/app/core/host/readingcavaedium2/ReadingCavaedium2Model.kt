package io.legado.app.core.host.readingcavaedium2

/**
 * 中庭（cavaedium2）纯数据模型。
 * 为什么这样做：把天井数与屋面宽收口成不可变快照，中庭感与渗漏判定由 Host 归一后回填；
 * 适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与 core/host 其他子包互不 import。
 * （`readingcavaedium` 旧包已占，类型名带 2 后缀避让。）
 */

/**
 * 中庭规格（不可变，外部只读）。
 *
 * @property impluvia 天井数，钳到 [1, 6]，越界计 clamped（判据①）。
 * @property roofMm 屋面宽 mm，钳到 [2000, 8000]，越界计 clamped（判据②）。
 */
data class Cavaedium2Spec(
    val impluvia: Int,
    val roofMm: Int,
)

/**
 * 中庭状态快照（不可变，外部只读）。
 *
 * @property spec 当前天井数与屋面宽；未设天井时为 Empty（判据⑥）。
 * @property atrium 中庭感 = min(1, 天井数/6×0.4 + 屋面宽/8000×0.6)，钳到 [0,1]（判据③）。
 * @property leaky 是否渗漏；屋面宽严格小于 3000 时为 true，计 leaky（判据④）。
 */
data class Cavaedium2State(
    val spec: Cavaedium2Spec,
    val atrium: Float,
    val leaky: Boolean,
)

/** 事件封闭集合：设天井数 / 设屋面宽 / 复位；钳制、渗漏与幂等规则收口在 [ReadingCavaedium2Host]。 */
sealed interface Readingcavaedium2Event {

    /** 设天井数；钳到 [1, 6]，越界计 clamped（判据①）。 */
    data class SetImpluvia(val n: Int) : Readingcavaedium2Event

    /** 设屋面宽 mm；钳到 [2000, 8000]，越界计 clamped（判据②）。 */
    data class SetRoof(val mm: Int) : Readingcavaedium2Event

    /** 复位到未设天井态；累计统计不清零。 */
    data object Reset : Readingcavaedium2Event
}

/** 本包内收口标记：常规接受 / 天井数或屋面宽钳制 / 渗漏触发 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class ReadingCavaedium2Mark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 天井数或屋面宽越界被钳回区间。 */
    CLAMPED,

    /** 屋面宽严格小于 3000，中庭渗漏。 */
    LEAKY,

    /** 连续相同 (impluvia, roofMm)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed（本包入参均为 Int，此分支不可达，仅随标记契约保留）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / leaky）/ Empty（未设天井）/ Failed。 */
enum class ReadingCavaedium2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
