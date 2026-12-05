package io.legado.app.core.host.readingbarrow

/**
 * 阅读书车纯数据模型（为什么这样做：把载书数与轮径折算成推行阻力与加轮标志的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 书车规格（不可变，外部只读）。
 *
 * @property loadCount 载书数，钳到 [0, 120]（判据①）。
 * @property wheelMm 轮径（mm），钳到 [30, 200]（判据②）。
 */
data class BarrowSpec(
    val loadCount: Int,
    val wheelMm: Float,
)

/**
 * 书车状态快照（不可变，外部只读）。
 *
 * @property spec 当前书车规格；未设书数时载书数 0、轮径 0（判据⑥ Empty 口径）。
 * @property resistance 推行阻力，钳到 [0, 1]（判据③）。
 * @property needsWheel 阻力 > 0.7 判为需加轮（判据④）。
 */
data class BarrowState(
    val spec: BarrowSpec,
    val resistance: Float,
    val needsWheel: Boolean,
)

/** 事件封闭集合：书车侧发动作，阻力规则收口在 [ReadingbarrowHost]。 */
sealed interface ReadingbarrowEvent {

    /** 上报载书数；越界钳到 [0, 120]，连续同书数同轮径幂等（判据①⑤）。 */
    data class DataReady(val n: Int) : ReadingbarrowEvent

    /** 设轮径；越界钳到 [30, 200]，连续同轮径同书数幂等（判据②⑤）。 */
    data class SetWheel(val mm: Float) : ReadingbarrowEvent

    /** 复位到未设书数态；累计统计不清零。 */
    data object Reset : ReadingbarrowEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 需加轮 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingbarrowMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 载书数或轮径越界被钳回。 */
    CLAMPED,

    /** 阻力过大，需加轮置位。 */
    NEEDS_WHEEL,

    /** 连续同书数同轮径，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / needsWheel）/ Empty（未设书数）/ Failed。 */
enum class ReadingbarrowStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
