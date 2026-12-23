package io.legado.app.core.host.readinglantern

/**
 * 阅读灯笼纯数据模型（为什么这样做：把灯芯亮度与灯罩透光率折算的照度、是否刺目
 * 收口成不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他
 * host 子包互不 import）。
 */

/**
 * 灯笼规格（不可变，外部只读）。
 *
 * @property wickLumen 灯芯亮度（流明），钳到 [0, 500]，越界计 clamped（判据①）。
 * @property shadeTransmittance 灯罩透光率 [0, 1]，钳到 [0, 1]，越界计 clamped（判据②）。
 */
data class LanternSpec(
    val wickLumen: Float,
    val shadeTransmittance: Float,
)

/**
 * 灯笼状态快照（不可变，外部只读）。
 *
 * @property spec 当前灯笼规格。
 * @property illuminance 照度 = min(1, 灯芯亮度/500 × 灯罩透光率)，钳到 [0, 1]（判据③）。
 * @property glaring 照度 > 0.8 且透光率 > 0.7 时为 true，计 glaring（判据④）。
 */
data class LanternState(
    val spec: LanternSpec,
    val illuminance: Float,
    val glaring: Boolean,
)

/** 事件封闭集合：排版侧发动作，亮度 / 透光率钳制与刺目判定规则收口在 [ReadinglanternHost]。 */
sealed interface ReadinglanternEvent {

    /** 上报灯芯亮度；钳到 [0, 500]，越界计 clamped（判据①）。 */
    data class SetWick(val l: Float) : ReadinglanternEvent

    /** 上报灯罩透光率 [0, 1]；钳到 [0, 1]，越界计 clamped（判据②）。 */
    data class SetShade(val t: Float) : ReadinglanternEvent

    /** 复位到未设灯芯态；累计统计不清零。 */
    data object Reset : ReadinglanternEvent
}

/** 本包内收口标记：常规接受 / 层级钳制 / 刺目 / 空态或 Failed 拒入 / 重复幂等。 */
enum class ReadinglanternMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 灯芯亮度或透光率越界被钳回区间。 */
    CLAMPED,

    /** 照度过亮且透光率过高，灯刺目。 */
    GLARING,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 连续相同输入，重复事件幂等不改状态。 */
    IDEMPOTENT,
}

/** 宿主四态：Ready / Degraded（有 clamped / glaring）/ Empty（未设灯芯）/ Failed。 */
enum class ReadinglanternStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
