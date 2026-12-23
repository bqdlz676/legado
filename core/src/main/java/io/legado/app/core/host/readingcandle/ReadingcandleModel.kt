package io.legado.app.core.host.readingcandle

/**
 * 读数烛纯数据模型（为什么这样做：把已读分钟数烧成燃点高度，剩余比例与将尽提示收口成
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 蜡烛规格（不可变，外部只读）。
 *
 * @property totalMinutes 总时长分钟；≤ 0 蜡烛不可用（判据①）。
 * @property burnedMinutes 已燃分钟，钳到 [0, totalMinutes]（判据②）。
 */
data class CandleSpec(
    val totalMinutes: Int,
    val burnedMinutes: Int,
)

/**
 * 读数烛状态快照（不可变，外部只读）。
 *
 * @property spec 当前蜡烛规格。
 * @property remainingRatio 剩余比例 = (total − burned) / total，恒在 [0, 1]（判据③）。
 * @property nearlyOut 剩余比例 < 0.1 时为 true（判据④）。
 */
data class CandleState(
    val spec: CandleSpec,
    val remainingRatio: Float,
    val nearlyOut: Boolean,
)

/** 事件封闭集合：阅读侧发动作，燃烧规则收口在 [ReadingcandleHost]。 */
sealed interface ReadingcandleEvent {

    /** 设总时长分钟；≤ 0 蜡烛不可用，Burn 被拒（判据①②）。 */
    data class SetTotal(val n: Int) : ReadingcandleEvent

    /** 燃烧分钟；≤ 0 被拒，已燃钳到 [0, total]（判据②⑤）。 */
    data class Burn(val minutes: Int) : ReadingcandleEvent

    /** 复位到未设总时长态；累计统计不清零。 */
    data object Reset : ReadingcandleEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 将尽提示 / 空态拒入 / 非法输入进 Failed。 */
enum class ReadingcandleMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 已燃分钟越界被钳回。 */
    CLAMPED,

    /** 剩余比例低于一成，进入将尽提示。 */
    NEARLY,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非法输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / nearly）/ Empty（未设总时长）/ Failed。 */
enum class ReadingcandleStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
