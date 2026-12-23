package io.legado.app.core.host.readingcollegium2

/**
 * 阅览室共读院纯数据模型（为什么这样做：把座席数与肃静度折算成在院人数与回读肃静度的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 共读院规格（不可变，外部只读）。
 *
 * @property seatCount 座席数，钳到 [1, 60]（判据①）。
 * @property quietLevel 肃静度归一值，钳到 [0, 1]（判据②）。
 */
data class CollegiumSpec(
    val seatCount: Int,
    val quietLevel: Float,
)

/**
 * 共读院状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；构造入参越界在 Host 入口钳回区间。
 * @property occupied 当前在院人数，钳到 [0, seatCount]（判据③）。
 * @property hush 肃静度回读，等于当前 quietLevel，规格未给折算权重故不另设公式。
 */
data class CollegiumState(
    val spec: CollegiumSpec,
    val occupied: Int,
    val hush: Float,
)

/** 事件封闭集合：共读院发动作，入座 / 离座 / 肃静规则收口在 [ReadingcollegiumHost]。 */
sealed interface ReadingcollegiumEvent {

    /** 入座：在院人数 +1，封顶座席数；满员再入不变（判据③⑤）。 */
    data object Enter : ReadingcollegiumEvent

    /** 离座：在院人数 -1，落地 0；空馆再离不变（判据③⑤）。 */
    data object Leave : ReadingcollegiumEvent

    /** 设肃静度；越界钳到 [0, 1]，连续同参幂等（判据②⑤）。 */
    data class SetQuiet(val q: Float) : ReadingcollegiumEvent

    /** 复位到构造初始规格；累计统计不清零。 */
    data object Reset : ReadingcollegiumEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 满员达成 / 同参幂等 / 空态拒入 / 非有限输入进 INVALID。 */
enum class CollegiumMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 肃静度越界被钳回区间。 */
    CLAMPED,

    /** 在院人数达到座席数，判为满员。 */
    FULL,

    /** 连续同参，状态未改。 */
    IDEMPOTENT,

    /** 空态 / 非法下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 INVALID。 */
    INVALID,
}

/** 宿主四态：Empty（空馆）/ Gathering（有人未满）/ Full（满员）/ Closed（已闭馆复位）。 */
enum class CollegiumStage {
    Empty,
    Gathering,
    Full,
    Closed,
}
