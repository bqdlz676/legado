package io.legado.app.core.host.readingpulpitum

/**
 * 读经台（pulpitum）纯数据模型（为什么这样做：把台面坡度、斗拱托数与折算出的展卷舒适度 /
 * 是否滑页收口成不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 读经台规格（不可变，外部只读）。
 *
 * @property slopeDeg 台面坡度（度），钳到 [0, 45]，越界计 clamped（判据①）。
 * @property bracketCount 斗拱托数，钳到 [1, 10]，越界计 clamped（判据②）。
 */
data class PulpitumSpec(
    val slopeDeg: Int,
    val bracketCount: Int,
)

/**
 * 读经台状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property comfort 展卷舒适度 = (45 − 坡度)/45×0.55 + 托数/10×0.45，取 min(1) 后钳到 [0,1]（判据③）。
 * @property slipping 是否滑页；坡度 > 35 时 slipping=true，计 slipping（判据④）。
 */
data class PulpitumState(
    val spec: PulpitumSpec,
    val comfort: Float,
    val slipping: Boolean,
)

/** 事件封闭集合：台侧发动作，钳制、滑页与幂等校验规则收口在 [ReadingpulpitumHost]。 */
sealed interface ReadingpulpitumEvent {

    /** 设台面坡度（度）；钳到 [0, 45]，越界计 clamped（判据①）。 */
    data class SetSlope(val n: Int) : ReadingpulpitumEvent

    /** 设斗拱托数；钳到 [1, 10]，越界计 clamped（判据②）。 */
    data class SetBrackets(val k: Int) : ReadingpulpitumEvent

    /** 复位到未设坡度态；累计统计不清零。 */
    data object Reset : ReadingpulpitumEvent
}

/** 本包内收口标记：常规接受 / 双向钳制 / 滑页 / 同值幂等 / 被拒 / 非法输入。 */
enum class ReadingpulpitumMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 坡度或托数越界被钳回区间。 */
    CLAMPED,

    /** 坡度 > 35，台面过陡滑页。 */
    SLIPPING,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设坡度 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非法输入落 Failed（防御性保留）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / slipping）/ Empty（未设坡度）/ Failed。 */
enum class ReadingpulpitumStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
