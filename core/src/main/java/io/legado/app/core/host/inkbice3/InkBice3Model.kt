package io.legado.app.core.host.inkbice3

/**
 * 石绿蓝（bice3）纯数据模型。
 * 为什么这样做：把研度与石青比收口成不可变快照，天青调与粗砺判定由 Host 归一后回填；
 * 适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与 core/host 其他子包互不 import。
 * （`inkbice` / `inkbice2` 旧包已占，类型名带 3 后缀避让。）
 */

/**
 * 石绿蓝规格（不可变，外部只读）。
 *
 * @property grind 研度，钳到 [0, 20]，越界计 clamped（判据①）。
 * @property azuriteRatio 石青比，钳到 [0, 1]，非有限浮点进 Failed（判据②）。
 */
data class Bice3Spec(
    val grind: Int,
    val azuriteRatio: Float,
)

/**
 * 石绿蓝状态快照（不可变，外部只读）。
 *
 * @property spec 当前研度与石青比；未设研度时为 Empty（判据⑥）。
 * @property cerulean 天青调 = min(1, 研度/20×0.6 + 石青比×0.4)，钳到 [0,1]（判据③）。
 * @property coarse 是否粗砺；研度严格小于 6 时为 true，计 coarse（判据④）。
 */
data class Bice3State(
    val spec: Bice3Spec,
    val cerulean: Float,
    val coarse: Boolean,
)

/** 事件封闭集合：设研度 / 设石青比 / 复位；钳制、粗砺与幂等规则收口在 [InkBice3Host]。 */
sealed interface Inkbice3Event {

    /** 设研度；钳到 [0, 20]，越界计 clamped（判据①）。 */
    data class SetGrind(val n: Int) : Inkbice3Event

    /** 设石青比；钳到 [0, 1]，非有限浮点进 Failed（判据②）。 */
    data class SetAzurite(val v: Float) : Inkbice3Event

    /** 复位到未设研度态；累计统计不清零。 */
    data object Reset : Inkbice3Event
}

/** 本包内收口标记：常规接受 / 研度或石青比钳制 / 粗砺触发 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class InkBice3Mark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 研度或石青比越界被钳回区间。 */
    CLAMPED,

    /** 研度严格小于 6，石色粗砺。 */
    COARSE,

    /** 连续相同 (grind, azuriteRatio)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / coarse）/ Empty（未设研度）/ Failed。 */
enum class InkBice3Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
