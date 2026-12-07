package io.legado.app.core.host.inkscarlet

/**
 * 猩红（inkscarlet）纯数据模型（为什么这样做：把银朱份数、胶水量与折算出的正红饱和度 /
 * 是否偏暗收口成不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与
 * core/host 其他子包互不 import）。
 */

/**
 * 猩红规格（不可变，外部只读）。
 *
 * @property vermilionParts 银朱份数，钳到 [0, 15]，越界计 clamped（判据①）。
 * @property binderRatio 胶水比例，钳到 [0, 1]，越界计 clamped（判据②）。
 */
data class ScarletSpec(
    val vermilionParts: Int,
    val binderRatio: Float,
)

/**
 * 猩红状态快照（不可变，外部只读）。
 *
 * @property spec 当前银朱份数与胶水比例；未设银朱时为 Empty（判据⑥）。
 * @property chroma 正红饱和度 = min(1, 银朱/15×0.8 + (1−胶水)×0.2)，钳到 [0,1]（判据③）。
 * @property darkened 是否偏暗；胶水 > 0.75 时为 true（判据④）。
 */
data class ScarletState(
    val spec: ScarletSpec,
    val chroma: Float,
    val darkened: Boolean,
)

/** 事件封闭集合：设银朱 / 设胶水 / 复位；钳制、偏暗与幂等校验规则收口在 [InkscarletHost]。 */
sealed interface InkscarletEvent {

    /** 设银朱份数；越界钳到 [0, 15]，计 clamped（判据①）。 */
    data class SetVermilion(val n: Int) : InkscarletEvent

    /** 设胶水比例；越界钳到 [0, 1]，非有限浮点落 Failed（判据②）。 */
    data class SetBinder(val v: Float) : InkscarletEvent

    /** 复位到未设银朱态；累计统计不清零。 */
    data object Reset : InkscarletEvent
}

/** 本包内收口标记：常规接受 / 双向钳制 / 偏暗触发 / 同值幂等 / 被拒 / 非法输入。 */
enum class InkscarletMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 银朱份数或胶水比例越界被钳回区间。 */
    CLAMPED,

    /** 胶水 > 0.75，正红被胶水压偏暗。 */
    DARKENED,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / darkened）/ Empty（未设银朱）/ Failed。 */
enum class InkscarletStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
