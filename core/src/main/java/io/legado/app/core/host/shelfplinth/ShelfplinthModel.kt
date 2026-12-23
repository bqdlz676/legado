package io.legado.app.core.host.shelfplinth

/**
 * 书架踢脚纯数据模型（为什么这样做：把踢脚高与离墙距收口成不可变快照，防潮裕度折算与
 * 贴墙判定由 Host 归一后回填；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与
 * core/host 其他子包互不 import）。
 */

/**
 * 书架踢脚规格（不可变，外部只读）。
 *
 * @property plinthHeightMm 踢脚高（毫米），钳到 [0,150]，越界计 clamped（判据①）。
 * @property wallGapMm 离墙距（毫米），钳到 [0,60]，越界计 clamped（判据②）。
 */
data class PlinthSpec(
    val plinthHeightMm: Float,
    val wallGapMm: Float,
)

/**
 * 书架踢脚状态快照（不可变，外部只读）。
 *
 * @property spec 当前踢脚高与离墙距；未设踢脚高时为 Empty（判据⑥）。
 * @property dampMargin 防潮裕度 = min(1, 踢脚高/150 × 0.5 + (1 - 离墙距/60) × 0.5)，钳到 [0,1]（判据③）。
 * @property snugAgainstWall 是否需贴墙；dampMargin < 0.3 时为 true（判据④）。
 */
data class PlinthState(
    val spec: PlinthSpec,
    val dampMargin: Float,
    val snugAgainstWall: Boolean,
)

/** 事件封闭集合：设踢脚高 / 设离墙距 / 复位；钳制、贴墙与幂等规则收口在 [ShelfplinthHost]。 */
sealed interface ShelfplinthEvent {

    /** 设踢脚高（毫米）；越界钳到 [0,150]，计 clamped（判据①）。 */
    data class SetHeight(val mm: Float) : ShelfplinthEvent

    /** 设离墙距（毫米）；越界钳到 [0,60]，计 clamped（判据②）。 */
    data class SetGap(val mm: Float) : ShelfplinthEvent

    /** 复位到未设踢脚高态；累计统计不清零。 */
    data object Reset : ShelfplinthEvent
}

/** 本包内收口标记：常规接受 / 踢脚高或离墙距钳制 / 贴墙触发 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class ShelfplinthMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 踢脚高或离墙距越界被钳回。 */
    CLAMPED,

    /** 触发贴墙判定（dampMargin < 0.3）。 */
    SNUG_AGAINST_WALL,

    /** 连续相同 (plinthHeightMm, wallGapMm)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 输入含非有限浮点，状态机进 Failed。 */
    FAILED_INPUT,
}

/** 宿主四态：Ready / Degraded（有 clamped / snugAgainstWall）/ Empty（未设踢脚高）/ Failed。 */
enum class ShelfplinthStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
