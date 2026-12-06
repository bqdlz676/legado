package io.legado.app.core.host.shelfmetope

/**
 * 间板纯数据模型（为什么这样做：把板宽与浮雕深度折算成立面节奏与是否空洞的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 间板规格（不可变，外部只读）。
 *
 * @property panelWidthMm 板宽（毫米），钳到 [40, 900]（判据①）。
 * @property reliefDepthMm 浮雕深度（毫米），钳到 [0, 60]（判据②）。
 */
data class MetopeSpec(
    val panelWidthMm: Float,
    val reliefDepthMm: Float,
)

/**
 * 间板状态快照（不可变，外部只读）。
 *
 * @property spec 当前间板规格；未设板宽时板宽恒 40、深度恒 0（判据⑥ Empty 口径）。
 * @property rhythm 立面节奏归一值，钳到 [0, 1]（判据③）。
 * @property hollow 浮雕深度严格小于 5 毫米时判空洞（判据④）。
 */
data class MetopeState(
    val spec: MetopeSpec,
    val rhythm: Float,
    val hollow: Boolean,
)

/** 事件封闭集合：间板发动作，立面节奏规则收口在 [ShelfmetopeHost]。 */
sealed interface ShelfmetopeEvent {

    /** 设板宽；越界钳到 [40, 900]，同板宽同深度幂等（判据①⑤）。 */
    data class SetWidth(val v: Float) : ShelfmetopeEvent

    /** 设浮雕深度；越界钳到 [0, 60]，同深度同板宽幂等（判据②⑤）。 */
    data class SetDepth(val v: Float) : ShelfmetopeEvent

    /** 复位到未设板宽态；累计统计不清零。 */
    data object Reset : ShelfmetopeEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 空洞 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfmetopeMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 板宽或浮雕深度越界被钳回。 */
    CLAMPED,

    /** 浮雕深度落空洞闸门以内，板判空洞。 */
    HOLLOW,

    /** 同板宽同深度，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / hollow）/ Empty（未设板宽）/ Failed。 */
enum class ShelfmetopeStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
