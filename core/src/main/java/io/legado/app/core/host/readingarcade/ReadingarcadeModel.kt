package io.legado.app.core.host.readingarcade

/**
 * 阅读拱廊纯数据模型（为什么这样做：把拱高与跨宽收口成不可变快照，明暗比折算与
 * 压抑判定由 Host 归一后回填；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与
 * core/host 其他子包互不 import）。
 */

/**
 * 阅读拱廊规格（不可变，外部只读）。
 *
 * @property archHeightDp 拱高（dp），钳到 [400,1600]，越界计 clamped（判据①）。
 * @property spanWidthDp 跨宽（dp），钳到 [300,1600]，越界计 clamped（判据②）。
 */
data class ArcadeSpec(
    val archHeightDp: Float,
    val spanWidthDp: Float,
)

/**
 * 阅读拱廊状态快照（不可变，外部只读）。
 *
 * @property spec 当前拱高与跨宽；未设拱高时为 Empty（判据⑥）。
 * @property lightRatio 明暗比 = min(1, 拱高/max(跨宽,1) × 0.5)，钳到 [0,1]（判据③）。
 * @property oppressive 是否压抑；lightRatio < 0.4 时为 true（判据④）。
 */
data class ArcadeState(
    val spec: ArcadeSpec,
    val lightRatio: Float,
    val oppressive: Boolean,
)

/** 事件封闭集合：设拱高 / 设跨宽 / 复位；钳制、压抑与幂等规则收口在 [ReadingarcadeHost]。 */
sealed interface ReadingarcadeEvent {

    /** 设拱高（dp）；越界钳到 [400,1600]，计 clamped（判据①）。 */
    data class SetArch(val dp: Float) : ReadingarcadeEvent

    /** 设跨宽（dp）；越界钳到 [300,1600]，计 clamped（判据②）。 */
    data class SetSpan(val dp: Float) : ReadingarcadeEvent

    /** 复位到未设拱高态；累计统计不清零。 */
    data object Reset : ReadingarcadeEvent
}

/** 本包内收口标记：常规接受 / 拱高或跨宽钳制 / 压抑触发 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class ReadingarcadeMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 拱高或跨宽越界被钳回。 */
    CLAMPED,

    /** 触发压抑判定（lightRatio < 0.4）。 */
    OPPRESSIVE,

    /** 连续相同 (archHeightDp, spanWidthDp)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 输入含非有限浮点，状态机进 Failed。 */
    FAILED_INPUT,
}

/** 宿主四态：Ready / Degraded（有 clamped / oppressive）/ Empty（未设拱高）/ Failed。 */
enum class ReadingarcadeStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
