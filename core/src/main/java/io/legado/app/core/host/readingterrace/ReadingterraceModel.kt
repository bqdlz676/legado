package io.legado.app.core.host.readingterrace

/**
 * 阅读露台纯数据模型（为什么这样做：把露台宽与围板高折算的私密感、是否外露收口成不可变快照；
 * 适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 露台规格（不可变，外部只读）。
 *
 * @property terraceWidthDp 露台宽（dp），钳到 [400, 2000]，越界计 clamped（判据①）。
 * @property parapetHeightDp 围板高（dp），钳到 [0, 300]，越界计 clamped（判据②）。
 */
data class TerraceSpec(
    val terraceWidthDp: Float,
    val parapetHeightDp: Float,
)

/**
 * 露台状态快照（不可变，外部只读）。
 *
 * @property spec 当前露台规格。
 * @property privacy 私密感 = min(1, 围板高/300 × 0.7 + (1 − 露台宽/2000) × 0.3)，钳到 [0, 1]（判据③）。
 * @property exposed 私密感 < 0.3 时为 true，计 exposed（判据④）。
 */
data class TerraceState(
    val spec: TerraceSpec,
    val privacy: Float,
    val exposed: Boolean,
)

/** 事件封闭集合：排版侧发动作，露台宽 / 围板高钳制与外露判定规则收口在 [ReadingterraceHost]。 */
sealed interface ReadingterraceEvent {

    /** 设露台宽（dp）；钳到 [400, 2000]，越界计 clamped（判据①⑤）。 */
    data class SetWidth(val w: Float) : ReadingterraceEvent

    /** 设围板高（dp）；钳到 [0, 300]，越界计 clamped（判据②⑤）。 */
    data class SetParapet(val h: Float) : ReadingterraceEvent

    /** 复位到未设露台宽态；累计统计不清零。 */
    data object Reset : ReadingterraceEvent
}

/** 本包内收口标记：常规接受 / 层级钳制 / 私密不足外露 / 空态或 Failed 拒入 / 重复幂等。 */
enum class ReadingterraceMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 露台宽或围板高越界被钳回区间。 */
    CLAMPED,

    /** 私密感不足阈值，露台外露。 */
    EXPOSED,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 连续相同输入，重复事件幂等不改状态。 */
    IDEMPOTENT,
}

/** 宿主四态：Ready / Degraded（有 clamped / exposed）/ Empty（未设露台宽）/ Failed。 */
enum class ReadingterraceStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
