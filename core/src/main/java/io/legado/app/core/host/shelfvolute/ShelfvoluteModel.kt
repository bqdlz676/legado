package io.legado.app.core.host.shelfvolute

/**
 * 书架涡卷纯数据模型（为什么这样做：把卷口眼距与卷身高度折算成卷势张力与是否塌陷的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 涡卷规格（不可变，外部只读）。
 *
 * @property eyeGapMm 卷口眼距（mm），钳到 [4, 40]（判据①）。
 * @property scrollHeightMm 卷身高度（mm），钳到 [20, 160]（判据②）。
 */
data class VoluteSpec(
    val eyeGapMm: Float,
    val scrollHeightMm: Float,
)

/**
 * 涡卷状态快照（不可变，外部只读）。
 *
 * @property spec 当前涡卷规格；未设卷口时眼距恒 0、高度 0（判据⑥ Empty 口径）。
 * @property tension 卷势张力归一值，钳到 [0, 1]（判据③）。
 * @property collapsed 张力严格小于 0.2 时判为塌陷（判据④）。
 */
data class VoluteState(
    val spec: VoluteSpec,
    val tension: Float,
    val collapsed: Boolean,
)

/** 事件封闭集合：书架涡卷发动作，涡卷规则收口在 [ShelfvoluteHost]。 */
sealed interface ShelfvoluteEvent {

    /** 设卷口眼距；越界钳到 [4, 40]，连续同眼距同高度幂等（判据①⑤）。 */
    data class SetEye(val g: Float) : ShelfvoluteEvent

    /** 设卷身高度；越界钳到 [20, 160]，连续同高度同眼距幂等（判据②⑤）。 */
    data class SetHeight(val h: Float) : ShelfvoluteEvent

    /** 复位到未设卷口态；累计统计不清零。 */
    data object Reset : ShelfvoluteEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 塌陷 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfvoluteMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 眼距或高度越界被钳回。 */
    CLAMPED,

    /** 张力低于塌陷闸门，涡卷判塌陷。 */
    COLLAPSED,

    /** 连续同眼距同高度，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / collapsed）/ Empty（未设卷口）/ Failed。 */
enum class ShelfvoluteStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
