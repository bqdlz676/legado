package io.legado.app.core.host.inkmalachite2

/**
 * 石绿墨纯数据模型（为什么这样做：把碎料比与胶结比折算成石绿层次与是否结饼的不可变快照；
 * 适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 石绿规格（不可变，外部只读）。
 *
 * @property crushRatio 碎料比，钳到 [0, 1]（判据①）。
 * @property binderRatio 胶结比，钳到 [0, 1]（判据②）。
 */
data class MalachiteSpec(
    val crushRatio: Float,
    val binderRatio: Float,
)

/**
 * 石绿状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；构造入参越界在 Host 入口钳回区间。
 * @property verdure 石绿层次 = min(1, 碎料比×0.62 + 胶结比×0.3)，钳到 [0, 1]（判据③）。
 * @property caked 是否已结饼；胶结比 < 0.15 恒为 false（判据④）。
 */
data class MalachiteState(
    val spec: MalachiteSpec,
    val verdure: Float,
    val caked: Boolean,
)

/** 事件封闭集合：石绿发动作，碎料比 / 胶结比 / 结饼规则收口在 [Inkmalachite2Host]。 */
sealed interface MalachiteEvent {

    /** 设碎料比；越界钳到 [0, 1]，连续同参幂等（判据①⑤）。 */
    data class SetCrush(val c: Float) : MalachiteEvent

    /** 设胶结比；越界钳到 [0, 1]，连续同参幂等（判据②⑤）。 */
    data class SetBinder(val b: Float) : MalachiteEvent

    /** 结饼：胶结比 ≥ 0.15 才成立；低于闸门则 caked=false（判据④）。 */
    data object Cake : MalachiteEvent

    /** 复位到构造初始规格；累计统计不清零。 */
    data object Reset : MalachiteEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 结饼达成 / 同参幂等 / 胶薄拒入 / 非有限输入进 INVALID。 */
enum class MalachiteMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 碎料比或胶结比越界被钳回区间。 */
    CLAMPED,

    /** 胶结比达标，结饼成立。 */
    VIVID,

    /** 连续同参，状态未改。 */
    IDEMPOTENT,

    /** 胶结比低于闸门，结饼被挡回。 */
    REJECTED,

    /** 非有限浮点输入进 INVALID。 */
    INVALID,
}

/** 宿主四态：Lumpy（初始未调）/ Crushed（已调参未结饼）/ Vivid（结饼达成）/ Reset（已复位）。 */
enum class MalachiteStage {
    Lumpy,
    Crushed,
    Vivid,
    Reset,
}
