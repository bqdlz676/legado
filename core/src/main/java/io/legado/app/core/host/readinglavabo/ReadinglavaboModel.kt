package io.legado.app.core.host.readinglavabo

/**
 * 洗手所纯数据模型（为什么这样做：把盆位数与水面流速折算成净手便利度与是否积水的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 洗手所规格（不可变，外部只读）。
 *
 * @property basins 盆位数，钳到 [1, 12]（判据①）。
 * @property flowRate 水面流速，钳到 [0, 3]（判据②）。
 */
data class LavaboSpec(
    val basins: Int,
    val flowRate: Float,
)

/**
 * 洗手所状态快照（不可变，外部只读）。
 *
 * @property spec 当前洗手所规格；未设盆位时盆位恒 1、流速恒 0（判据⑥ Empty 口径）。
 * @property convenience 净手便利归一值，钳到 [0, 1]（判据③）。
 * @property pooling 水面流速严格小于 0.3 时判积水（判据④）。
 */
data class LavaboState(
    val spec: LavaboSpec,
    val convenience: Float,
    val pooling: Boolean,
)

/** 事件封闭集合：洗手所发动作，便利规则收口在 [ReadinglavaboHost]。 */
sealed interface ReadinglavaboEvent {

    /** 设盆位数；越界钳到 [1, 12]，连续同位同速幂等（判据①⑤）。 */
    data class SetBasins(val n: Int) : ReadinglavaboEvent

    /** 设水面流速；越界钳到 [0, 3]，连续同速同位幂等（判据②⑤）。 */
    data class SetFlow(val v: Float) : ReadinglavaboEvent

    /** 复位到未设盆位态；累计统计不清零。 */
    data object Reset : ReadinglavaboEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 积水 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadinglavaboMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 盆位或流速越界被钳回。 */
    CLAMPED,

    /** 流速落积水闸门以下，洗手所判积水。 */
    POOLING,

    /** 连续同位同速，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / pooling）/ Empty（未设盆位）/ Failed。 */
enum class ReadinglavaboStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
