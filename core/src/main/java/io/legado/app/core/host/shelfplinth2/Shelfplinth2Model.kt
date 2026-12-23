package io.legado.app.core.host.shelfplinth2

/**
 * 勒脚纯数据模型（为什么这样做：把基底高与步数折算成托底度与当前步数的不可变快照；
 * 适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 勒脚规格（不可变，外部只读）。
 *
 * @property baseHeight 基底高归一值，钳到 [0, 1]（判据①）。
 * @property stepCount 步数（台阶档），钳到 [1, 4]（判据②）。
 */
data class PlinthSpec(
    val baseHeight: Float,
    val stepCount: Int,
)

/**
 * 勒脚状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；构造入参越界在 Host 入口钳回区间。
 * @property footing 托底度，按判据③折算并钳到 [0, 1]。
 * @property steps 当前步数；SetSteps 一次落定，Set 不增减步数。
 */
data class PlinthState(
    val spec: PlinthSpec,
    val footing: Float,
    val steps: Int,
)

/** 事件封闭集合：勒脚发动作，基底高 / 步数 / 落定规则收口在 [Shelfplinth2Host]。 */
sealed interface Shelfplinth2Event {

    /** 设基底高；越界钳到 [0, 1]，连续同参幂等（判据①⑤）。 */
    data class SetBase(val b: Float) : Shelfplinth2Event

    /** 设步数；越界钳到 [1, 4]，连续同参幂等（判据②⑤）。 */
    data class SetSteps(val n: Int) : Shelfplinth2Event

    /** 落定：按当前基底高 / 步数回读托底度，footing > 0.7 即入 Set（判据④）。 */
    data object Set : Shelfplinth2Event

    /** 复位到构造初始规格；累计统计不清零。 */
    data object Reset : Shelfplinth2Event
}

/** 本包内收口标记：常规接受 / 越界钳制 / 落定达成 / 同参幂等 / 空态拒入 / 非有限输入进 INVALID。 */
enum class PlinthMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 基底高或步数越界被钳回区间。 */
    CLAMPED,

    /** 落定后 footing > 0.7，判为落定达成。 */
    SET,

    /** 连续同参，状态未改。 */
    IDEMPOTENT,

    /** 空态 / 非法下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 INVALID。 */
    INVALID,
}

/** 宿主四态：Loose（散置未铺）/ Bedded（已调参未落定）/ Set（落定达成）/ Reset（已复位）。 */
enum class PlinthStage {
    Loose,
    Bedded,
    Set,
    Reset,
}
