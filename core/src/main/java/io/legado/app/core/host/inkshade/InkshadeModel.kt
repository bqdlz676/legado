package io.legado.app.core.host.inkshade

/**
 * 墨阴纯数据模型（为什么这样做：把背光面比与墨面灰度折算成阴翳深度与是否死黑的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 墨阴规格（不可变，外部只读）。
 *
 * @property shadowAreaRatio 背光面比，钳到 [0, 1]（判据①）。
 * @property inkGrayness 墨面灰度，钳到 [0, 1]（判据②）。
 */
data class ShadeSpec(
    val shadowAreaRatio: Float,
    val inkGrayness: Float,
)

/**
 * 墨阴状态快照（不可变，外部只读）。
 *
 * @property spec 当前墨阴规格；未设背光比时背光比恒 0、灰度 0（判据⑥ Empty 口径）。
 * @property depth 阴翳深度，按判据③折算并钳到 [0, 1]。
 * @property deadBlack 墨面灰度 > 0.92 判为死黑（判据④）。
 */
data class ShadeState(
    val spec: ShadeSpec,
    val depth: Float,
    val deadBlack: Boolean,
)

/** 事件封闭集合：墨阴发动作，背光比 / 灰度规则收口在 [InkshadeHost]。 */
sealed interface InkshadeEvent {

    /** 设背光面比；越界钳到 [0, 1]，连续同比同灰度幂等（判据①⑤）。 */
    data class SetArea(val a: Float) : InkshadeEvent

    /** 设墨面灰度；越界钳到 [0, 1]，连续同灰度同比幂等（判据②⑤）。 */
    data class SetGrayness(val g: Float) : InkshadeEvent

    /** 复位到未设背光比态；累计统计不清零。 */
    data object Reset : InkshadeEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 死黑 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkshadeMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 背光比或灰度越界被钳回。 */
    CLAMPED,

    /** 灰度超过死黑阈值，判死黑。 */
    DEAD_BLACK,

    /** 连续同比同灰度，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / deadBlack）/ Empty（未设背光比）/ Failed。 */
enum class InkshadeStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
