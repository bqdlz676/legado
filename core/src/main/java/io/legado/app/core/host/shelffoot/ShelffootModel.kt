package io.legado.app.core.host.shelffoot

/**
 * 书架地脚纯数据模型（为什么这样做：把脚垫厚度与地面坡度折算成水平裕度与是否需调平的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 地脚规格（不可变，外部只读）。
 *
 * @property padThicknessMm 脚垫厚度（mm），钳到 [0, 30]（判据①）。
 * @property floorSlopeDeg 地面坡度（度），钳到 [0, 5]（判据②）。
 */
data class FootSpec(
    val padThicknessMm: Float,
    val floorSlopeDeg: Float,
)

/**
 * 地脚状态快照（不可变，外部只读）。
 *
 * @property spec 当前地脚规格；未设脚垫时厚度 0、坡度 0（判据⑥ Empty 口径）。
 * @property levelMargin 水平裕度，钳到 [0, 1]（判据③）。
 * @property needsLeveling 裕度低于 0.3 判为需调平（判据④）。
 */
data class FootState(
    val spec: FootSpec,
    val levelMargin: Float,
    val needsLeveling: Boolean,
)

/** 事件封闭集合：地脚侧发动作，折算规则收口在 [ShelffootHost]。 */
sealed interface ShelffootEvent {

    /** 上报脚垫厚度；越界钳到 [0, 30]，连续同厚度同坡度幂等（判据①⑤）。 */
    data class SetPad(val t: Float) : ShelffootEvent

    /** 上报地面坡度；越界钳到 [0, 5]，连续同坡度同厚度幂等（判据②⑤）。 */
    data class SetSlope(val s: Float) : ShelffootEvent

    /** 复位到未设脚垫态；累计统计不清零。 */
    data object Reset : ShelffootEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 需调平 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelffootMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 脚垫厚度或地面坡度越界被钳回。 */
    CLAMPED,

    /** 水平裕度低于阈值，需调平置位。 */
    NEEDS_LEVELING,

    /** 连续同厚度同坡度，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / needsLeveling）/ Empty（未设脚垫）/ Failed。 */
enum class ShelffootStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
