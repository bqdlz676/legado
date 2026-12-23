package io.legado.app.core.host.shelfcyma

/**
 * 书架反曲线檐纯数据模型（为什么这样做：把波峰数与波幅折算成曲线张力与是否断裂的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 曲线檐规格（不可变，外部只读）。
 *
 * @property waveCount 波峰数，钳到 [1, 16]（判据①）。
 * @property amplitudeMm 波幅（mm），钳到 [2, 40]（判据②）。
 */
data class CymaSpec(
    val waveCount: Int,
    val amplitudeMm: Float,
)

/**
 * 曲线檐状态快照（不可变，外部只读）。
 *
 * @property spec 当前曲线檐规格；未设波数时波峰恒 0、波幅 0（判据⑥ Empty 口径）。
 * @property tension 曲线张力归一值，钳到 [0, 1]（判据③）。
 * @property fractured 波幅严格大于 32 时判为断裂（判据④）。
 */
data class CymaState(
    val spec: CymaSpec,
    val tension: Float,
    val fractured: Boolean,
)

/** 事件封闭集合：书架曲线檐发动作，张力规则收口在 [ShelfcymaHost]。 */
sealed interface ShelfcymaEvent {

    /** 设波峰数；越界钳到 [1, 16]，连续同波数同波幅幂等（判据①⑤）。 */
    data class SetWaves(val n: Int) : ShelfcymaEvent

    /** 设波幅；越界钳到 [2, 40]，连续同波幅同波数幂等（判据②⑤）。 */
    data class SetAmplitude(val a: Float) : ShelfcymaEvent

    /** 复位到未设波数态；累计统计不清零。 */
    data object Reset : ShelfcymaEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 断裂 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfcymaMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 波数或波幅越界被钳回。 */
    CLAMPED,

    /** 波幅超限，曲线檐判断裂。 */
    FRACTURED,

    /** 连续同波数同波幅，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / fractured）/ Empty（未设波数）/ Failed。 */
enum class ShelfcymaStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
