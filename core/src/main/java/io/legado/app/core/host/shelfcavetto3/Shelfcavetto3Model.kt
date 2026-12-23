package io.legado.app.core.host.shelfcavetto3

/**
 * 凹圆线脚（cavetto）纯数据模型（为什么这样做：把凹深、厚度与折算出的线脚轮廓 / 是否薄刃收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 凹圆线脚规格（不可变，外部只读）。
 *
 * @property hollowMm 凹深（mm），钳到 [10, 90]，越界计 clamped（判据①）。
 * @property thicknessMm 厚度（mm），钳到 [5, 45]，越界计 clamped（判据②）。
 */
data class Cavetto3Spec(
    val hollowMm: Int,
    val thicknessMm: Int,
)

/**
 * 线脚状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property contour 轮廓感 = 凹深/90×0.6 + 厚度/45×0.4，取 min(1) 后钳到 [0,1]（判据③）。
 * @property knifeEdge 是否薄刃；厚度 < 12 时 knifeEdge=true，计 knifeEdge（判据④）。
 */
data class Cavetto3State(
    val spec: Cavetto3Spec,
    val contour: Float,
    val knifeEdge: Boolean,
)

/** 事件封闭集合：线脚侧发动作，钳制、薄刃与幂等校验规则收口在 [Shelfcavetto3Host]。 */
sealed interface Shelfcavetto3Event {

    /** 设凹深（mm）；钳到 [10, 90]，越界计 clamped（判据①）。 */
    data class SetHollow(val mm: Int) : Shelfcavetto3Event

    /** 设厚度（mm）；钳到 [5, 45]，越界计 clamped（判据②）。 */
    data class SetThickness(val mm: Int) : Shelfcavetto3Event

    /** 复位到未设凹深态；累计统计不清零。 */
    data object Reset : Shelfcavetto3Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 薄刃 / 同值幂等 / 被拒 / 非法输入。 */
enum class Shelfcavetto3Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 凹深或厚度越界被钳回区间。 */
    CLAMPED,

    /** 厚度 < 12，线脚成薄刃。 */
    KNIFE_EDGE,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设凹深 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / knifeEdge）/ Empty（未设凹深）/ Failed。 */
enum class Shelfcavetto3Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
