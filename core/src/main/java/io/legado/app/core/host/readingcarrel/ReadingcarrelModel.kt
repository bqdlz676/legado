package io.legado.app.core.host.readingcarrel

/**
 * 阅书龛纯数据模型（为什么这样做：把龛位数与隔光板率折算成独占专注度与是否互扰的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 阅书龛规格（不可变，外部只读）。
 *
 * @property niches 龛位数，钳到 [1, 60]（判据①）。
 * @property screenRatio 隔光板率，钳到 [0, 1]（判据②）。
 */
data class CarrelSpec(
    val niches: Int,
    val screenRatio: Float,
)

/**
 * 阅书龛状态快照（不可变，外部只读）。
 *
 * @property spec 当前阅书龛规格；未设龛位时龛位恒 1、隔光板率恒 0（判据⑥ Empty 口径）。
 * @property privacy 独占专注归一值，钳到 [0, 1]（判据③）。
 * @property disturbed 隔光板率严格小于 0.25 时判互扰（判据④）。
 */
data class CarrelState(
    val spec: CarrelSpec,
    val privacy: Float,
    val disturbed: Boolean,
)

/** 事件封闭集合：阅书龛发动作，专注规则收口在 [ReadingcarrelHost]。 */
sealed interface ReadingcarrelEvent {

    /** 设龛位数；越界钳到 [1, 60]，连续同位同板幂等（判据①⑤）。 */
    data class SetNiches(val n: Int) : ReadingcarrelEvent

    /** 设隔光板率；越界钳到 [0, 1]，连续同板同位幂等（判据②⑤）。 */
    data class SetScreens(val v: Float) : ReadingcarrelEvent

    /** 复位到未设龛位态；累计统计不清零。 */
    data object Reset : ReadingcarrelEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 互扰 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingcarrelMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 龛位数或隔光板率越界被钳回。 */
    CLAMPED,

    /** 隔光板率落互扰闸门以内，阅书龛判互扰。 */
    DISTURBED,

    /** 连续同位同板，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / disturbed）/ Empty（未设龛位）/ Failed。 */
enum class ReadingcarrelStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
