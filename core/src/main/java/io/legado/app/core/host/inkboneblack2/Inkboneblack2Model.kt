package io.legado.app.core.host.inkboneblack2

/**
 * 骨黑墨纯数据模型（为什么这样做：把炭料比与胶料比折算成墨色深度与是否已退火的不可变快照；
 * 适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 骨黑墨规格（不可变，外部只读）。
 *
 * @property charRatio 炭料比归一值，钳到 [0, 1]（判据①）。
 * @property glueRatio 胶料比归一值，钳到 [0, 1]（判据②）。
 */
data class BoneblackSpec(
    val charRatio: Float,
    val glueRatio: Float,
)

/**
 * 骨黑墨状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；构造入参越界在 Host 入口钳回区间。
 * @property depth 墨色深度，按判据③折算并钳到 [0, 1]。
 * @property cooled 是否已退火；炭料比 > 0.6 时须经 Cool 事件才置 true（判据④）。
 */
data class BoneblackState(
    val spec: BoneblackSpec,
    val depth: Float,
    val cooled: Boolean,
)

/** 事件封闭集合：骨黑墨发动作，炭料 / 胶料 / 退火规则收口在 [Inkboneblack2Host]。 */
sealed interface Inkboneblack2Event {

    /** 设炭料比；越界钳到 [0, 1]，连续同参幂等（判据①⑤）。 */
    data class SetChar(val c: Float) : Inkboneblack2Event

    /** 设胶料比；越界钳到 [0, 1]，连续同参幂等（判据②⑤）。 */
    data class SetGlue(val g: Float) : Inkboneblack2Event

    /** 退火：按当前炭料 / 胶料回读深度，depth > 0.7 即入 Deep（判据③④）。 */
    data object Cool : Inkboneblack2Event

    /** 复位到构造初始规格；累计统计不清零。 */
    data object Reset : Inkboneblack2Event
}

/** 本包内收口标记：常规接受 / 越界钳制 / 深墨达成 / 同参幂等 / 空态拒入 / 非有限输入进 INVALID。 */
enum class BoneblackMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 炭料比或胶料比越界被钳回区间。 */
    CLAMPED,

    /** 退火后 depth > 0.7，判为深墨达成。 */
    DEEP,

    /** 连续同参，状态未改。 */
    IDEMPOTENT,

    /** 空态 / 非法下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 INVALID。 */
    INVALID,
}

/** 宿主四态：Raw（未煅生料）/ Burnt（已调参未达深墨）/ Deep（深墨达成）/ Reset（已复位）。 */
enum class BoneblackStage {
    Raw,
    Burnt,
    Deep,
    Reset,
}
