package io.legado.app.core.host.readingatrium3

/**
 * 中庭（atrium，类型名带 3 避让既有 readingatrium / readingatrium2）纯数据模型
 * （为什么这样做：把院宽、廊柱数与折算出的空气通透度 / 是否穿堂风收口成不可变快照；
 * 适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与 core/host 其他子包互不 import）。
 */

/**
 * 中庭规格（不可变，外部只读）。
 *
 * @property courtMm 院宽（mm），钳到 [1200, 8000]，越界计 clamped（判据①）。
 * @property porticoes 廊柱数，钳到 [0, 8]，越界计 clamped（判据②）。
 */
data class Atrium3Spec(
    val courtMm: Int,
    val porticoes: Int,
)

/**
 * 中庭状态快照（不可变，外部只读）。
 *
 * @property spec 当前院宽与廊柱数；未设院宽时为 Empty（判据⑥）。
 * @property airiness 空气通透度 = min(1, 院宽/8000×0.55 + 廊柱/8×0.45)，钳到 [0,1]（判据③）。
 * @property draughty 是否穿堂风；院宽 > 6000 时为 true（判据④）。
 */
data class Atrium3State(
    val spec: Atrium3Spec,
    val airiness: Float,
    val draughty: Boolean,
)

/** 事件封闭集合：设院宽 / 设廊柱 / 复位；钳制、穿堂风与幂等校验规则收口在 [Readingatrium3Host]。 */
sealed interface Readingatrium3Event {

    /** 设院宽（mm）；越界钳到 [1200, 8000]，计 clamped（判据①）。 */
    data class SetCourt(val mm: Int) : Readingatrium3Event

    /** 设廊柱数；越界钳到 [0, 8]，计 clamped（判据②）。 */
    data class SetPorticoes(val n: Int) : Readingatrium3Event

    /** 复位到未设院宽态；累计统计不清零。 */
    data object Reset : Readingatrium3Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 穿堂风触发 / 同值幂等 / 被拒 / 非法输入。 */
enum class Readingatrium3Mark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 院宽或廊柱数越界被钳回区间。 */
    CLAMPED,

    /** 院宽 > 6000，形成穿堂风。 */
    DRAUGHTY,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 输入非法，状态机进 Failed（本包 Int 入口下对称保留，当前事件集不可达）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / draughty）/ Empty（未设院宽）/ Failed。 */
enum class Readingatrium3Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
