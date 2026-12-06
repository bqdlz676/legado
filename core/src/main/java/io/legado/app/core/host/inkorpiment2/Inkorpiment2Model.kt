package io.legado.app.core.host.inkorpiment2

/**
 * 雌黄墨纯数据模型（为什么这样做：把硫比与胶比折算成墨色光泽与毒性标记的不可变快照；
 * 适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 雌黄墨规格（不可变，外部只读）。
 *
 * @property sulfurRatio 硫比归一值，钳到 [0, 1]（判据①）。
 * @property glueRatio 胶比归一值，钳到 [0, 1]（判据②）。
 */
data class OrpimentSpec(
    val sulfurRatio: Float,
    val glueRatio: Float,
)

/**
 * 雌黄墨状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；构造入参越界在 Host 入口钳回区间。
 * @property luster 墨色光泽，按判据③折算并钳到 [0, 1]。
 * @property toxic 毒性标记：硫比严格大于 0.7 置真，否则置假（判据④）。
 */
data class OrpimentState(
    val spec: OrpimentSpec,
    val luster: Float,
    val toxic: Boolean,
)

/** 事件封闭集合：雌黄墨发动作，硫比 / 胶比 / 研磨规则收口在 [Inkorpiment2Host]。 */
sealed interface Inkorpiment2Event {

    /** 设硫比；越界钳到 [0, 1]，连续同参幂等（判据①⑤）。 */
    data class SetSulfur(val s: Float) : Inkorpiment2Event

    /** 设胶比；越界钳到 [0, 1]，连续同参幂等（判据②⑤）。 */
    data class SetGlue(val g: Float) : Inkorpiment2Event

    /** 研磨：按当前硫比 / 胶比回读光泽，光泽 > 0.7 即入 Lustrous。 */
    data object Polish : Inkorpiment2Event

    /** 复位到构造初始规格；累计统计不清零。 */
    data object Reset : Inkorpiment2Event
}

/** 本包内收口标记：常规接受 / 越界钳制 / 光泽达成 / 同参幂等 / 空态拒入 / 非有限输入进 INVALID。 */
enum class OrpimentMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 硫比或胶比越界被钳回区间。 */
    CLAMPED,

    /** 研磨后光泽 > 0.7，判为光泽达成。 */
    LUSTROUS,

    /** 连续同参，状态未改。 */
    IDEMPOTENT,

    /** 空态 / 非法下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 INVALID。 */
    INVALID,
}

/** 宿主四态：Dull（初墨无光）/ Polished（已调参未达光泽）/ Lustrous（光泽达成）/ Reset（已复位）。 */
enum class OrpimentStage {
    Dull,
    Polished,
    Lustrous,
    Reset,
}
