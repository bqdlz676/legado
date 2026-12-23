package io.legado.app.core.host.shelfgorge

/**
 * 槽口（shelfgorge）纯数据模型（为什么这样做：把槽宽、槽深与折算出的卡卷牢固度 /
 * 是否夹伤收口成不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与
 * core/host 其他子包互不 import）。
 */

/**
 * 槽口规格（不可变，外部只读）。
 *
 * @property slotWidthMm 槽宽（mm），钳到 [6, 80]，越界计 clamped（判据①）。
 * @property slotDepthMm 槽深（mm），钳到 [3, 60]，越界计 clamped（判据②）。
 */
data class GorgeSpec(
    val slotWidthMm: Int,
    val slotDepthMm: Int,
)

/**
 * 槽口状态快照（不可变，外部只读）。
 *
 * @property spec 当前槽宽与槽深；未设槽宽时为 Empty（判据⑥）。
 * @property holding 卡卷牢固度 = min(1, 槽深/槽宽×1.4)，钳到 [0,1]（判据③）。
 * @property pinching 是否夹伤；槽宽 < 12 时为 true（判据④）。
 */
data class GorgeState(
    val spec: GorgeSpec,
    val holding: Float,
    val pinching: Boolean,
)

/** 事件封闭集合：设槽宽 / 设槽深 / 复位；钳制、夹伤与幂等校验规则收口在 [ShelfgorgeHost]。 */
sealed interface GorgeEvent {

    /** 设槽宽（mm）；越界钳到 [6, 80]，计 clamped（判据①）。 */
    data class SetWidth(val mm: Int) : GorgeEvent

    /** 设槽深（mm）；越界钳到 [3, 60]，计 clamped（判据②）。 */
    data class SetDepth(val mm: Int) : GorgeEvent

    /** 复位到未设槽宽态；累计统计不清零。 */
    data object Reset : GorgeEvent
}

/** 本包内收口标记：常规接受 / 双向钳制 / 夹伤触发 / 同值幂等 / 被拒 / 非法输入。 */
enum class ShelfgorgeMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 槽宽或槽深越界被钳回区间。 */
    CLAMPED,

    /** 槽宽 < 12，卡卷被夹伤。 */
    PINCHED,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 输入非法，状态机进 Failed（本包 Int 入口下对称保留，当前事件集不可达）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / pinched）/ Empty（未设槽宽）/ Failed。 */
enum class ShelfgorgeStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
