package io.legado.app.core.host.readingcloister

/**
 * 阅读回廊纯数据模型（为什么这样做：把廊宽与柱距收口成不可变快照，静谧度折算与
 * 嘈杂判定由 Host 归一后回填；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与
 * core/host 其他子包互不 import）。
 */

/**
 * 阅读回廊规格（不可变，外部只读）。
 *
 * @property corridorWidthDp 廊宽（dp），钳到 [600,2400]，越界计 clamped（判据①）。
 * @property pillarGapDp 柱距（dp），钳到 [200,1200]，越界计 clamped（判据②）。
 */
data class CloisterSpec(
    val corridorWidthDp: Float,
    val pillarGapDp: Float,
)

/**
 * 阅读回廊状态快照（不可变，外部只读）。
 *
 * @property spec 当前廊宽与柱距；未设廊宽时为 Empty（判据⑥）。
 * @property quietness 静谧度 = min(1, (1 - 柱距/1200) × 0.6 + 廊宽/2400 × 0.4)，钳到 [0,1]（判据③）。
 * @property noisy 是否嘈杂；quietness < 0.35 时为 true（判据④）。
 */
data class CloisterState(
    val spec: CloisterSpec,
    val quietness: Float,
    val noisy: Boolean,
)

/** 事件封闭集合：设廊宽 / 设柱距 / 复位；钳制、嘈杂与幂等规则收口在 [ReadingcloisterHost]。 */
sealed interface ReadingcloisterEvent {

    /** 设廊宽（dp）；越界钳到 [600,2400]，计 clamped（判据①）。 */
    data class SetWidth(val w: Float) : ReadingcloisterEvent

    /** 设柱距（dp）；越界钳到 [200,1200]，计 clamped（判据②）。 */
    data class SetGap(val g: Float) : ReadingcloisterEvent

    /** 复位到未设廊宽态；累计统计不清零。 */
    data object Reset : ReadingcloisterEvent
}

/** 本包内收口标记：常规接受 / 廊宽或柱距钳制 / 嘈杂触发 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class ReadingcloisterMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 廊宽或柱距越界被钳回。 */
    CLAMPED,

    /** 触发嘈杂判定（quietness < 0.35）。 */
    NOISY,

    /** 连续相同 (corridorWidthDp, pillarGapDp)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 输入含非有限浮点，状态机进 Failed。 */
    FAILED_INPUT,
}

/** 宿主四态：Ready / Degraded（有 clamped / noisy）/ Empty（未设廊宽）/ Failed。 */
enum class ReadingcloisterStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
