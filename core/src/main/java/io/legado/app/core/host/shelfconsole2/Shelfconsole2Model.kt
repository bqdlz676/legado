package io.legado.app.core.host.shelfconsole2

/**
 * 涡卷托座纯数据模型（为什么这样做：把涡卷出挑深度与卷草数折算的卷曲率、卷草计数收口成
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 涡卷托座规格（不可变，外部只读）。
 *
 * @property voluteDepth 涡卷出挑深度，钳到 [0, 1]，越界计 clamped（判据①）。
 * @property scrollCount 卷草数，钳到 [1, 6]，越界计 clamped（判据②）。
 */
data class Console2Spec(
    val voluteDepth: Float,
    val scrollCount: Int,
)

/**
 * 托座状态快照（不可变，外部只读）。
 *
 * @property spec 当前托座规格。
 * @property curl 卷曲率 = min(1, voluteDepth×0.8 + scrolls×0.03)，钳到 [0, 1]（判据③）。
 * @property scrolls 当前卷草数（已钳制，快照回读）。
 */
data class Console2State(
    val spec: Console2Spec,
    val curl: Float,
    val scrolls: Int,
)

/** 事件封闭集合：排版侧发动作，深度 / 卷草数钳制与卷曲判定规则收口在 [Shelfconsole2Host]。 */
sealed interface Shelfconsole2Event {

    /** 设涡卷出挑深度；钳到 [0, 1]，越界计 clamped（判据①⑤）。 */
    data class SetVolute(val d: Float) : Shelfconsole2Event

    /** 设卷草数；钳到 [1, 6]，越界计 clamped（判据②⑤）。 */
    data class SetScrolls(val n: Int) : Shelfconsole2Event

    /** 执行一次卷曲：按判据③重算 curl，按判据④落 Curled / Overcurled。 */
    data object Curl : Shelfconsole2Event

    /** 复位到 Reset 态；累计统计不清零。 */
    data object Reset : Shelfconsole2Event
}

/** 本包内收口标记：常规接受 / 越界钳制 / 过卷 / 同参幂等 / 非有限输入拒入。 */
enum class Console2Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 深度或卷草数越界被钳回。 */
    CLAMPED,

    /** curl 越过过卷闸门，托座过卷。 */
    OVERCURLED,

    /** 连续同深度同卷草，状态未改。 */
    IDEMPOTENT,

    /** 非有限浮点输入被挡回的动作。 */
    REJECTED,
}

/** 宿主四态：Straight（未卷曲）/ Curled（卷曲未过卷）/ Overcurled（过卷）/ Reset（复位后）。 */
enum class Console2Stage {
    Straight,
    Curled,
    Overcurled,
    Reset,
}
