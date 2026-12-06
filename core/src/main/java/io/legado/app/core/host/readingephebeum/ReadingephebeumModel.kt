package io.legado.app.core.host.readingephebeum

/**
 * 练技厅纯数据模型（为什么这样做：把练习位与陪练轮次折算成研习强度与是否过载的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 练技厅规格（不可变，外部只读）。
 *
 * @property stations 练习位，钳到 [1, 48]（判据①）。
 * @property drillRounds 陪练轮次，钳到 [0, 20]（判据②）。
 */
data class EphebeumSpec(
    val stations: Int,
    val drillRounds: Int,
)

/**
 * 练技厅状态快照（不可变，外部只读）。
 *
 * @property spec 当前练技厅规格；未设练习位时恒 0 / 0（判据⑥ Empty 口径）。
 * @property intensity 研习强度归一值，钳到 [0, 1]（判据③）。
 * @property overloaded 陪练轮次严格大于 16 时判过载（判据④）。
 */
data class EphebeumState(
    val spec: EphebeumSpec,
    val intensity: Float,
    val overloaded: Boolean,
)

/** 事件封闭集合：练技厅动作，研习强度与过载规则收口在 [ReadingephebeumHost]。 */
sealed interface ReadingephebeumEvent {

    /** 设练习位；越界钳到 [1, 48]，连续同位同轮幂等（判据①⑤）。 */
    data class SetStations(val n: Int) : ReadingephebeumEvent

    /** 设陪练轮次；越界钳到 [0, 20]，连续同轮同位幂等（判据②⑤）。 */
    data class SetDrills(val r: Int) : ReadingephebeumEvent

    /** 复位到未设练习位态；累计统计不清零。 */
    data object Reset : ReadingephebeumEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 过载 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingephebeumMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 练习位或陪练轮次越界被钳回。 */
    CLAMPED,

    /** 陪练轮次落过载闸门以内，判过载。 */
    OVERLOADED,

    /** 连续同位同轮，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / overloaded）/ Empty（未设练习位）/ Failed。 */
enum class ReadingephebeumStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
