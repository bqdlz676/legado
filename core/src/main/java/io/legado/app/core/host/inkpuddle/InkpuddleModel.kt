package io.legado.app.core.host.inkpuddle

/**
 * 墨洼纯数据模型（为什么这样做：把纸面低洼处的洼深与倾斜角折算的墨面半径、反光收口成
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 单洼规格（不可变，外部只读）。
 *
 * @property depthMm 洼深（mm），钳到 [0, 0.8]，越界计 clamped（判据①）。
 * @property tiltDeg 纸面倾斜角（度），钳到 [0, 90]，越界计 clamped（判据②）。
 */
data class PuddleSpec(
    val depthMm: Float,
    val tiltDeg: Float,
)

/**
 * 墨洼状态快照（不可变，外部只读）。
 *
 * @property spec 当前墨洼规格。
 * @property poolRadius 墨面半径 = 1.2 + depthMm × 3，钳到 [1.2, 3.6]；洼深为 0 时恒 0（判据③⑤）。
 * @property gleam 近乎水平且洼深 > 0.3 时为 true，计 gleamed（判据④）。
 */
data class PuddleState(
    val spec: PuddleSpec,
    val poolRadius: Float,
    val gleam: Boolean,
)

/** 事件封闭集合：纸面侧发动作，洼深 / 倾角钳制与反光判定规则收口在 [InkpuddleHost]。 */
sealed interface InkpuddleEvent {

    /** 设洼深；钳到 [0, 0.8]，越界计 clamped；洼深为 0 计 flat（判据①⑤）。 */
    data class SetDepth(val depthMm: Float) : InkpuddleEvent

    /** 设倾斜角；钳到 [0, 90]，越界计 clamped（判据②）。 */
    data class SetTilt(val tiltDeg: Float) : InkpuddleEvent

    /** 复位到未设洼深态；累计统计不清零。 */
    data object Reset : InkpuddleEvent
}

/** 本包内收口标记：常规接受 / 层级钳制 / 反光 / 干洼 / 空态拒入 / 重复幂等。 */
enum class InkpuddleMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 洼深或倾角越界被钳回区间。 */
    CLAMPED,

    /** 近乎水平且洼深 > 0.3，出现反光点。 */
    GLEAMED,

    /** 洼深为 0，纸面无墨洼。 */
    FLAT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 连续相同输入，重复事件幂等不改状态。 */
    IDEMPOTENT,
}

/** 宿主四态：Ready / Degraded（有 clamped / gleamed / flat）/ Empty（未设洼深）/ Failed。 */
enum class InkpuddleStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
