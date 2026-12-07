package io.legado.app.core.host.inkpalesienna

/**
 * 淡赭配色纯数据模型（为什么这样做：把砂份与铁比折算成浅褐调 / 是否粗糙收口成不可变快照；
 * 适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 淡赭规格（不可变，外部只读）。
 *
 * @property sand 砂份，钳到 [0, 18]，越界计 clamped（判据①）。
 * @property ironRatio 铁比，钳到 [0, 1]，越界计 clamped（判据②）。
 */
data class PalesiennaSpec(
    val sand: Int,
    val ironRatio: Float,
)

/**
 * 淡赭状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property buff 浅褐调 = 砂份/18×0.6 + 铁比×0.4，取 min(1) 后钳到 [0,1]（判据③）。
 * @property gritty 是否粗糙；铁比 < 0.2 时 gritty=true，计 gritty（判据④）。
 */
data class PalesiennaState(
    val spec: PalesiennaSpec,
    val buff: Float,
    val gritty: Boolean,
)

/** 事件封闭集合：配色侧发动作，钳制、粗糙与幂等校验规则收口在 [InkPalesiennaHost]。 */
sealed interface InkpalesiennaEvent {

    /** 设砂份；钳到 [0, 18]，越界计 clamped（判据①）。 */
    data class SetSand(val n: Int) : InkpalesiennaEvent

    /** 设铁比；钳到 [0, 1]，须先设砂份，否则拒入；非有限浮点落 Failed（判据②⑤）。 */
    data class SetIron(val v: Float) : InkpalesiennaEvent

    /** 复位到未设砂份态；累计统计不清零。 */
    data object Reset : InkpalesiennaEvent
}

/** 本包内收口标记：常规接受 / 双向钳制 / 粗糙 / 同值幂等 / 被拒 / 非法输入。 */
enum class InkpalesiennaMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 砂份或铁比越界被钳回区间。 */
    CLAMPED,

    /** 铁比 < 0.2，质地粗糙。 */
    GRITTY,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设砂份 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / gritty）/ Empty（未设砂份）/ Failed。 */
enum class InkpalesiennaStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
