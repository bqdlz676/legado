package io.legado.app.core.host.bookinlay

/**
 * 镶嵌纯数据模型（为什么这样做：把封面中央嵌片的种类与封面尺寸折算的嵌位、留边收口成
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 嵌片规格（不可变，外部只读）。
 *
 * @property kind 嵌片种类，只允许 "玉"/"贝"/"漆"/"木"，其他回落 "漆"，计 invalid（判据①）。
 * @property widthMm 嵌片宽度（mm），钳到 [10, 200]，越界计 clamped（判据②）。
 */
data class InlaySpec(
    val kind: String,
    val widthMm: Float,
)

/**
 * 镶嵌状态快照（不可变，外部只读）。
 *
 * @property spec 当前嵌片规格。
 * @property insetMm 嵌位留边 = max(6, widthMm × 0.06)，恒在 [6, 12]（判据③）。
 * @property fit 嵌片宽度不超过封面估算宽 120mm 为 true；超出为 false，计 oversize（判据④）。
 */
data class InlayState(
    val spec: InlaySpec,
    val insetMm: Float,
    val fit: Boolean,
)

/** 事件封闭集合：装帧侧发动作，种类白名单、宽度钳制与嵌位判定规则收口在 [BookinlayHost]。 */
sealed interface BookinlayEvent {

    /** 设嵌片种类；白名单外回落 "漆"，计 invalid（判据①）。 */
    data class SetKind(val kind: String) : BookinlayEvent

    /** 设嵌片宽度；钳到 [10, 200]，越界计 clamped（判据②）。 */
    data class SetWidth(val widthMm: Float) : BookinlayEvent

    /** 复位到未设种类态；累计统计不清零。 */
    data object Reset : BookinlayEvent
}

/** 本包内收口标记：常规接受 / 非法种类 / 宽度钳制 / 超封面宽 / 重复幂等 / 空态拒入。 */
enum class BookinlayMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 种类不在白名单，回落 "漆"。 */
    INVALID,

    /** 宽度越界被钳回 [10, 200]。 */
    CLAMPED,

    /** 宽度超过封面估算宽 120mm，嵌片放不下。 */
    OVERSIZE,

    /** 连续相同输入，重复事件幂等不改状态。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,
}

/** 宿主四态：Ready / Degraded（有 invalid / clamped / oversize）/ Empty（未设种类）/ Failed。 */
enum class BookinlayStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
