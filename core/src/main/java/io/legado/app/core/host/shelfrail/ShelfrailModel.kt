package io.legado.app.core.host.shelfrail

/**
 * 书架挡条纯数据模型（为什么这样做：把挡条高与倾角折算的防倒率、是否妨碍取书
 * 收口成不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他
 * host 子包互不 import）。
 */

/**
 * 挡条规格（不可变，外部只读）。
 *
 * @property railHeightMm 挡条高 mm，钳到 [10, 60]，越界计 clamped（判据①）。
 * @property tiltDeg 挡条倾角度，钳到 [0, 45]，越界计 clamped（判据②）。
 */
data class RailSpec(
    val railHeightMm: Float,
    val tiltDeg: Float,
)

/**
 * 挡条状态快照（不可变，外部只读）。
 *
 * @property spec 当前挡条规格。
 * @property antiFall 防倒率 = min(1, 挡条高/60 × 0.7 + 倾角/45 × 0.3)，钳到 [0, 1]（判据③）。
 * @property blocksRetrieval 倾角 > 30 时为 true，计 blocks（判据④）。
 */
data class RailState(
    val spec: RailSpec,
    val antiFall: Float,
    val blocksRetrieval: Boolean,
)

/** 事件封闭集合：排版侧发动作，挡条高 / 倾角钳制与妨碍取书判定规则收口在 [ShelfrailHost]。 */
sealed interface ShelfrailEvent {

    /** 上报挡条高 mm；钳到 [10, 60]，越界计 clamped（判据①）。 */
    data class SetHeight(val h: Float) : ShelfrailEvent

    /** 上报挡条倾角度；钳到 [0, 45]，越界计 clamped（判据②）。 */
    data class SetTilt(val a: Float) : ShelfrailEvent

    /** 复位到未设挡条高态；累计统计不清零。 */
    data object Reset : ShelfrailEvent
}

/** 本包内收口标记：常规接受 / 层级钳制 / 妨碍取书 / 空态或 Failed 拒入 / 重复幂等。 */
enum class ShelfrailMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 挡条高或倾角越界被钳回区间。 */
    CLAMPED,

    /** 倾角过大，妨碍取书。 */
    BLOCKS,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 连续相同输入，重复事件幂等不改状态。 */
    IDEMPOTENT,
}

/** 宿主四态：Ready / Degraded（有 clamped / blocks）/ Empty（未设挡条高）/ Failed。 */
enum class ShelfrailStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
