package io.legado.app.core.host.readingpergula

/**
 * 阅读前廊（pergula）纯数据模型（为什么这样做：把廊柱数与檐口跨距的归一结果收口成不可变快照；
 * 适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 前廊规格（不可变，外部只读）。
 *
 * @property colonnade 廊柱数，钳到 [2, 40]（判据①）。
 * @property eaveSpanM 檐口跨距（米），钳到 [0.5, 6]（判据②）。
 */
data class PergulaSpec(
    val colonnade: Int,
    val eaveSpanM: Float,
)

/**
 * 前廊状态快照（不可变，外部只读）。
 *
 * @property spec 当前前廊规格；无廊况时廊柱恒 2、跨距恒 0.5（判据⑥ Empty 口径）。
 * @property shade 遮阳适读度折算值，钳到 [0, 1]，1 为全遮阳（判据③）。
 * @property leaking 是否漏光；跨距 < 1.5 米时为 true（判据④）。
 */
data class PergulaState(
    val spec: PergulaSpec,
    val shade: Float,
    val leaking: Boolean,
)

/** 事件封闭集合：封面侧发动作，前廊规则收口在 [ReadingpergulaHost]。 */
sealed interface ReadingpergulaEvent {

    /** 设廊柱数；越界钳到 [2, 40]，连续相同廊柱 + 跨距幂等（判据①⑤）。 */
    data class SetColonnade(val n: Int) : ReadingpergulaEvent

    /** 设檐口跨距（米）；越界钳到 [0.5, 6]，连续相同廊柱 + 跨距幂等（判据②⑤）。 */
    data class SetSpan(val v: Float) : ReadingpergulaEvent

    /** 复位到无廊况态；累计统计不清零。 */
    data object Reset : ReadingpergulaEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 漏光置位 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingpergulaMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 廊柱数或跨距越界被钳回。 */
    CLAMPED,

    /** 跨距小于漏光阈值，前廊漏光。 */
    LEAKING,

    /** 连续相同廊柱 + 跨距，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / leaking）/ Empty（未设廊柱）/ Failed。 */
enum class ReadingpergulaStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
