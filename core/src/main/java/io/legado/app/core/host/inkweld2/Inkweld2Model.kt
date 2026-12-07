package io.legado.app.core.host.inkweld2

/**
 * 焊色（weld）纯数据模型（为什么这样做：把赭石份与油比折算的漆膜厚实度 / 是否发黏收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与 core/host 其他子包互不 import）。
 *
 * 注：旧 `inkweld` 包已被历史契约占用，本包类型名一律带 2 后缀，并存不合并。
 */

/**
 * 焊色规格（不可变，外部只读）。
 *
 * @property ochreParts 赭石份，钳到 [0, 16]，越界计 clamped（判据①）。
 * @property oilRatio 油比，钳到 [0, 1]，越界计 clamped（判据②）。
 */
data class Inkweld2Spec(
    val ochreParts: Int,
    val oilRatio: Float,
)

/**
 * 焊色状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property body 漆膜厚实度 = 赭份/16×0.6 + 油比×0.4，取 min(1) 后钳到 [0,1]（判据③）。
 * @property gummy 是否发黏；油比 > 0.85 时 gummy=true，计 gummy（判据④）。
 */
data class Inkweld2State(
    val spec: Inkweld2Spec,
    val body: Float,
    val gummy: Boolean,
)

/** 事件封闭集合：焊色侧发动作，钳制、发黏与幂等校验规则收口在 [Inkweld2Host]。 */
sealed interface Inkweld2Event {

    /** 设赭石份；钳到 [0, 16]，越界计 clamped（判据①）。 */
    data class SetOchre(val n: Int) : Inkweld2Event

    /** 设油比；钳到 [0, 1]，非有限值落 Failed（判据②）。 */
    data class SetOil(val v: Float) : Inkweld2Event

    /** 复位到未设赭份态；累计统计不清零。 */
    data object Reset : Inkweld2Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 发黏 / 同值幂等 / 被拒 / 非法输入。 */
enum class Inkweld2Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 赭份或油比越界被钳回区间。 */
    CLAMPED,

    /** 油比 > 0.85，漆膜发黏。 */
    GUMMY,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设赭份 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / gummy）/ Empty（未设赭份）/ Failed。 */
enum class Inkweld2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
