package io.legado.app.core.host.shelfcolophon

/**
 * 书架题签纯数据模型（为什么这样做：把签条宽与墨字密度折算成辨识度与是否拥挤难辨的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 题签规格（不可变，外部只读）。
 *
 * @property labelWidthMm 签条宽（毫米），钳到 [20, 120]（判据①）。
 * @property glyphDensity 墨字密度 [0, 1]，钳到 [0, 1]（判据②）。
 */
data class ColophonSpec(
    val labelWidthMm: Float,
    val glyphDensity: Float,
)

/**
 * 题签状态快照（不可变，外部只读）。
 *
 * @property spec 当前题签规格；未设签条宽时宽恒 0、密度恒 0（判据⑥ Empty 口径）。
 * @property legibility 辨识度，钳到 [0, 1]（判据③）。
 * @property crowded 辨识度 < 0.3 判为拥挤难辨（判据④）。
 */
data class ColophonState(
    val spec: ColophonSpec,
    val legibility: Float,
    val crowded: Boolean,
)

/** 事件封闭集合：题签发动作，签宽 / 墨密规则收口在 [ShelfcolophonHost]。 */
sealed interface ShelfcolophonEvent {

    /** 设签条宽；越界钳到 [20, 120]，连续同宽同密幂等（判据①⑤）。 */
    data class SetWidth(val w: Float) : ShelfcolophonEvent

    /** 设墨字密度；越界钳到 [0, 1]，连续同密同宽幂等（判据②⑤）。 */
    data class SetDensity(val d: Float) : ShelfcolophonEvent

    /** 复位到未设签条宽态；累计统计不清零。 */
    data object Reset : ShelfcolophonEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 拥挤难辨 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfcolophonMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 签宽或墨密越界被钳回区间。 */
    CLAMPED,

    /** 辨识度 < 0.3，判为拥挤难辨。 */
    CROWDED,

    /** 连续同签宽同墨密，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / crowded）/ Empty（未设签条宽）/ Failed。 */
enum class ShelfcolophonStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
