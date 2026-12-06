package io.legado.app.core.host.readingorangery

/**
 * 阅读橙园温室纯数据模型（为什么这样做：把玻璃格数与湿度折算成冬日阅读光与是否返潮的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有温室 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 橙园温室规格（不可变，外部只读）。
 *
 * @property glassPaneCount 玻璃格数，钳到 [4, 40]（判据①）。
 * @property humidityRatio 湿度比，钳到 [0, 1]（判据②）。
 */
data class OrangerySpec(
    val glassPaneCount: Int,
    val humidityRatio: Float,
)

/**
 * 橙园温室状态快照（不可变，外部只读）。
 *
 * @property spec 当前温室规格；未设玻璃时格数恒 4、湿度恒 0（判据⑥ Empty 口径）。
 * @property winterLight 冬日阅读光，按判据③折算并钳到 [0, 1]。
 * @property damp 湿度 > 0.8 判为返潮（判据④）。
 */
data class OrangeryState(
    val spec: OrangerySpec,
    val winterLight: Float,
    val damp: Boolean,
)

/** 事件封闭集合：温室发动作，格数 / 湿度规则收口在 [ReadingorangeryHost]。 */
sealed interface ReadingorangeryEvent {

    /** 设玻璃格数；越界钳到 [4, 40]，连续同格同湿幂等（判据①⑤）。 */
    data class SetPanes(val n: Int) : ReadingorangeryEvent

    /** 设湿度比；越界钳到 [0, 1]，连续同湿同格幂等（判据②⑤）。 */
    data class SetHumidity(val r: Float) : ReadingorangeryEvent

    /** 复位到未设玻璃态；累计统计不清零。 */
    data object Reset : ReadingorangeryEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 返潮 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingorangeryMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 格数或湿度越界被钳回区间。 */
    CLAMPED,

    /** 湿度 > 0.8，判为返潮。 */
    DAMP,

    /** 连续同格同湿，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / damp）/ Empty（未设玻璃）/ Failed。 */
enum class ReadingorangeryStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
