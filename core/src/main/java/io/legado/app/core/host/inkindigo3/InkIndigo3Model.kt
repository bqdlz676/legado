package io.legado.app.core.host.inkindigo3

/**
 * 靛蓝（indigo3）纯数据模型。
 * 为什么这样做：把缸数与靛比收口成不可变快照，牛仔调与花斑判定由 Host 归一后回填；
 * 适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与 core/host 其他子包互不 import。
 * （`inkindigo` / `inkindigo2` 旧包已占，类型名带 3 后缀避让。）
 */

/**
 * 靛蓝规格（不可变，外部只读）。
 *
 * @property vat 染缸数，钳到 [0, 22]，越界计 clamped（判据①）。
 * @property indigoRatio 靛比，钳到 [0, 1]，越界计 clamped（判据②）。
 */
data class Indigo3Spec(
    val vat: Int,
    val indigoRatio: Float,
)

/**
 * 靛蓝状态快照（不可变，外部只读）。
 *
 * @property spec 当前缸数与靛比；未设缸数时为 Empty（判据⑥）。
 * @property denim 牛仔调 = min(1, 缸数/22×0.65 + 靛比×0.35)，钳到 [0,1]（判据③）。
 * @property uneven 是否花斑；靛比严格小于 0.26 时为 true，计 uneven（判据④）。
 */
data class Indigo3State(
    val spec: Indigo3Spec,
    val denim: Float,
    val uneven: Boolean,
)

/** 事件封闭集合：设缸数 / 设靛比 / 复位；钳制、花斑与幂等规则收口在 [InkIndigo3Host]。 */
sealed interface Inkindigo3Event {

    /** 设缸数；钳到 [0, 22]，越界计 clamped（判据①）。 */
    data class SetVat(val n: Int) : Inkindigo3Event

    /** 设靛比；钳到 [0, 1]，非有限浮点进 Failed（判据②）。 */
    data class SetIndigo(val v: Float) : Inkindigo3Event

    /** 复位到未设缸数态；累计统计不清零。 */
    data object Reset : Inkindigo3Event
}

/** 本包内收口标记：常规接受 / 缸数或靛比钳制 / 花斑触发 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class InkIndigo3Mark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 缸数或靛比越界被钳回区间。 */
    CLAMPED,

    /** 靛比严格小于 0.26，染色花斑。 */
    UNEVEN,

    /** 连续相同 (vat, indigoRatio)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / uneven）/ Empty（未设缸数）/ Failed。 */
enum class InkIndigo3Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
