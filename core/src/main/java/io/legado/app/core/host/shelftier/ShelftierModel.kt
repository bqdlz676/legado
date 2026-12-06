package io.legado.app.core.host.shelftier

/**
 * 书架层档纯数据模型（为什么这样做：把层档高与最高书高收口成不可变快照，适配率折算与
 * 书脊挤压判定由 Host 归一后回填；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与
 * core/host 其他子包互不 import）。
 */

/**
 * 书架层档规格（不可变，外部只读）。
 *
 * @property tierHeightMm 层档高（毫米），钳到 [150,450]，越界计 clamped（判据①）。
 * @property tallestBookMm 最高书高（毫米），钳到 [80,420]，越界计 clamped（判据②）。
 */
data class TierSpec(
    val tierHeightMm: Float,
    val tallestBookMm: Float,
)

/**
 * 书架层档状态快照（不可变，外部只读）。
 *
 * @property spec 当前层档高与最高书高；未设层高时为 Empty（判据⑥）。
 * @property fitRatio 适配率 = min(1, (层档高 - 最高书高) / max(层档高,1) × 2)，钳到 [0,1]（判据③）。
 * @property squeezed 是否挤压书脊；fitRatio < 0.1 时为 true（判据④）。
 */
data class TierState(
    val spec: TierSpec,
    val fitRatio: Float,
    val squeezed: Boolean,
)

/** 事件封闭集合：设层档高 / 设最高书高 / 复位；钳制、挤压与幂等规则收口在 [ShelftierHost]。 */
sealed interface ShelftierEvent {

    /** 设层档高（毫米）；越界钳到 [150,450]，计 clamped（判据①）。 */
    data class SetTier(val mm: Float) : ShelftierEvent

    /** 设最高书高（毫米）；越界钳到 [80,420]，计 clamped（判据②）。 */
    data class SetBook(val mm: Float) : ShelftierEvent

    /** 复位到未设层高态；累计统计不清零。 */
    data object Reset : ShelftierEvent
}

/** 本包内收口标记：常规接受 / 层档高或书高钳制 / 书脊挤压触发 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class ShelftierMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 层档高或最高书高越界被钳回。 */
    CLAMPED,

    /** 触发书脊挤压判定（fitRatio < 0.1）。 */
    SQUEEZED,

    /** 连续相同 (tierHeightMm, tallestBookMm)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 输入含非有限浮点，状态机进 Failed。 */
    FAILED_INPUT,
}

/** 宿主四态：Ready / Degraded（有 clamped / squeezed）/ Empty（未设层高）/ Failed。 */
enum class ShelftierStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
