package io.legado.app.core.host.readingglebe

/**
 * 阅读园地纯数据模型（为什么这样做：把地块数与日照时数归一后的静读氛围、
 * 贫瘠判定收口成不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，
 * 本包与其他 host 子包互不 import）。
 */

/**
 * 园地规格（不可变，外部只读）。
 *
 * @property plotCount 地块数，钳到 [1, 16]（判据①）。
 * @property sunHours 日照时数（小时），钳到 [0, 12]（判据②）。
 */
data class GlebeSpec(
    val plotCount: Int,
    val sunHours: Float,
)

/**
 * 园地状态快照（不可变，外部只读）。
 *
 * @property spec 当前园地规格；未设地块数时块数取下限、日照取下限（判据⑥ Empty）。
 * @property ambience 静读氛围归一值，钳到 [0, 1]（判据③）。
 * @property barren 是否贫瘠；氛围 < 0.25 为 true（判据④）。
 */
data class GlebeState(
    val spec: GlebeSpec,
    val ambience: Float,
    val barren: Boolean,
)

/** 事件封闭集合：排版侧发动作，园地规则收口在 [ReadingglebeHost]。 */
sealed interface ReadingglebeEvent {

    /** 设地块数；越界钳到 [1, 16]，同块同日照幂等（判据①⑤）。 */
    data class SetPlots(val n: Int) : ReadingglebeEvent

    /** 设日照时数；越界钳到 [0, 12]，同块同日照幂等（判据②⑤）。 */
    data class SetSun(val h: Float) : ReadingglebeEvent

    /** 复位到无地块数态；累计统计不清零。 */
    data object Reset : ReadingglebeEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 贫瘠 / 同参幂等 / 拒入 / 非有限输入进 Failed。 */
enum class GlebeMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 地块数或日照时数越界被钳回。 */
    CLAMPED,

    /** 氛围低于阈值，园地贫瘠。 */
    BARREN,

    /** 连续同块同日照，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / barren）/ Empty（未设地块数）/ Failed。 */
enum class GlebeStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
