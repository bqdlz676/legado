package io.legado.app.core.host.readingchapel

/**
 * 阅读小堂纯数据模型（为什么这样做：把堂高与彩窗比折算成静穆度与是否炫光的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 小堂规格（不可变，外部只读）。
 *
 * @property naveHeightDp 堂高（dp），钳到 [600, 2400]（判据①）。
 * @property glassRatio 彩窗比 [0, 1]，钳到 [0, 1]（判据②）。
 */
data class ChapelSpec(
    val naveHeightDp: Float,
    val glassRatio: Float,
)

/**
 * 小堂状态快照（不可变，外部只读）。
 *
 * @property spec 当前小堂规格；未设堂高时高恒 0、窗比恒 0（判据⑥ Empty 口径）。
 * @property solemnity 静穆度，钳到 [0, 1]（判据③）。
 * @property dazzled 彩窗比 > 0.85 判为炫光（判据④）。
 */
data class ChapelState(
    val spec: ChapelSpec,
    val solemnity: Float,
    val dazzled: Boolean,
)

/** 事件封闭集合：小堂发动作，堂高 / 窗比规则收口在 [ReadingchapelHost]。 */
sealed interface ReadingchapelEvent {

    /** 设堂高；越界钳到 [600, 2400]，连续同高同窗幂等（判据①⑤）。 */
    data class SetHeight(val h: Float) : ReadingchapelEvent

    /** 设彩窗比；越界钳到 [0, 1]，连续同窗同高幂等（判据②⑤）。 */
    data class SetGlass(val g: Float) : ReadingchapelEvent

    /** 复位到未设堂高态；累计统计不清零。 */
    data object Reset : ReadingchapelEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 炫光 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingchapelMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 堂高或窗比越界被钳回区间。 */
    CLAMPED,

    /** 彩窗比 > 0.85，判为炫光。 */
    DAZZLED,

    /** 连续同高同窗，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / dazzled）/ Empty（未设堂高）/ Failed。 */
enum class ReadingchapelStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
