package io.legado.app.core.host.readingperipteros

/**
 * 周柱廊（peripteros）纯数据模型。
 * 为什么这样做：把柱数与廊宽（毫米）收口成不可变快照，通透度与穿风判定由
 * Host 归一后回填；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与
 * core/host 其他子包互不 import。
 */

/**
 * 周柱廊规格（不可变，外部只读）。
 *
 * @property columns 柱数，钳到 [4, 24]，越界计 clamped（判据①）。
 * @property walkwayMm 廊宽毫米数，钳到 [800, 3000]，越界计 clamped（判据②）。
 */
data class PeripterosSpec(
    val columns: Int,
    val walkwayMm: Int,
)

/**
 * 周柱廊状态快照（不可变，外部只读）。
 *
 * @property spec 当前柱数与廊宽；未设柱数时为 Empty（判据⑥）。
 * @property airy 通透度 = min(1, 柱数/24×0.5 + 廊宽/3000×0.5)，钳到 [0,1]（判据③）。
 * @property draughty 是否穿风；廊宽严格大于 2400mm 时为 true（判据④）。
 */
data class PeripterosState(
    val spec: PeripterosSpec,
    val airy: Float,
    val draughty: Boolean,
)

/** 事件封闭集合：设柱数 / 设廊宽 / 复位；钳制、穿风与幂等规则收口在 [ReadingperipterosHost]。 */
sealed interface ReadingperipterosEvent {

    /** 设柱数；钳到 [4, 24]，越界计 clamped（判据①）。 */
    data class SetColumns(val n: Int) : ReadingperipterosEvent

    /** 设廊宽毫米数；钳到 [800, 3000]，越界计 clamped（判据②）。 */
    data class SetWalkway(val mm: Int) : ReadingperipterosEvent

    /** 复位到未设柱数态；累计统计不清零。 */
    data object Reset : ReadingperipterosEvent
}

/** 本包内收口标记：常规接受 / 柱数或廊宽钳制 / 穿风触发 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class ReadingperipterosMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 柱数或廊宽越界被钳回区间。 */
    CLAMPED,

    /** 廊宽严格大于 2400mm，穿风过甚。 */
    DRAUGHTY,

    /** 连续相同 (columns, walkwayMm)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 输入非法，状态机进 Failed（本包入参为 Int，此标记不可达）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / draughty）/ Empty（未设柱数）/ Failed。 */
enum class ReadingperipterosStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
