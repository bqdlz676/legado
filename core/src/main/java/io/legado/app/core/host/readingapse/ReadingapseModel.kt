package io.legado.app.core.host.readingapse

/**
 * 阅读半圆后殿纯数据模型（为什么这样做：把弧半径与龛深折算的围合感、压抑状态收口成
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 后殿规格（不可变，外部只读）。
 *
 * @property arcRadiusMm 弧半径（mm），钳到 [800, 4000]，越界计 clamped（判据①）。
 * @property nicheDepthMm 龛深（mm），钳到 [100, 900]，越界计 clamped（判据②）。
 */
data class ApseSpec(
    val arcRadiusMm: Float,
    val nicheDepthMm: Float,
)

/**
 * 后殿状态快照（不可变，外部只读）。
 *
 * @property spec 当前后殿规格。
 * @property enclosure 围合感 = min(1, 弧半径/4000×0.4 + 龛深/900×0.6)，钳到 [0, 1]（判据③）。
 * @property oppressive 龛深 / 弧半径 > 0.5 时为 true，计 oppressive（判据④）。
 */
data class ApseState(
    val spec: ApseSpec,
    val enclosure: Float,
    val oppressive: Boolean,
)

/** 事件封闭集合：排版侧发动作，弧半径 / 龛深钳制与压抑判定规则收口在 [ReadingapseHost]。 */
sealed interface ReadingapseEvent {

    /** 设弧半径（mm）；钳到 [800, 4000]，越界计 clamped（判据①⑤）。 */
    data class SetRadius(val r: Float) : ReadingapseEvent

    /** 设龛深（mm）；钳到 [100, 900]，越界计 clamped（判据②⑤）。 */
    data class SetDepth(val d: Float) : ReadingapseEvent

    /** 复位到未设弧半径态；累计统计不清零。 */
    data object Reset : ReadingapseEvent
}

/** 本包内收口标记：常规接受 / 层级钳制 / 后殿压抑 / 空态或 Failed 拒入 / 非有限输入 / 重复幂等。 */
enum class ReadingapseMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 弧半径或龛深越界被钳回。 */
    CLAMPED,

    /** 龛深相对弧半径越过压抑闸门，后殿压抑。 */
    OPPRESSIVE,

    /** 连续同半径同龛深，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / oppressive）/ Empty（未设弧半径）/ Failed。 */
enum class ReadingapseStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
