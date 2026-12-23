package io.legado.app.core.host.readinghourglass

/**
 * 阅读沙漏纯数据模型（为什么这样做：把本次阅读的总时长、已漏时长与两侧沙量比例收口成不可变快照；
 * 适用条件：纯 JVM 调度层，不持有画布 / 平台类型，三包互不 import，也不引用 core/host 其他子包）。
 */

/**
 * 沙漏规格（不可变，外部只读）。
 *
 * @property totalMin 本次阅读总时长（分钟）；≤ 0 表示未设总时长，沙漏不可用（判据①）。
 * @property elapsedMin 已读时长（分钟），钳到 [0, totalMin]（判据③）。
 */
data class HourglassSpec(
    val totalMin: Int,
    val elapsedMin: Int,
)

/**
 * 沙漏状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；未设总时长时 totalMin 为 0（判据⑥ Empty）。
 * @property topRatio 上半（剩余）沙量 = (total - elapsed) / total（判据④）。
 * @property bottomRatio 下半（已读）沙量 = elapsed / total；与 topRatio 之和恒为 1（判据④）。
 */
data class HourglassState(
    val spec: HourglassSpec,
    val topRatio: Float,
    val bottomRatio: Float,
)

/** 事件封闭集合：沙漏侧发动作，拒入 / 钳制 / 末段提示规则收口在 [ReadinghourglassHost]。 */
sealed interface ReadinghourglassEvent {

    /** 设总时长（分钟）；≤ 0 不作为有效总时长（判据①）。 */
    data class SetTotal(val n: Int) : ReadinghourglassEvent

    /** 漏下指定分钟；总时长未设或 min ≤ 0 被拒（判据①②）；超出总时长钳回（判据③）。 */
    data class Drain(val min: Int) : ReadinghourglassEvent

    /** 复位到未设总时长态；累计统计不清零。 */
    data object Reset : ReadinghourglassEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 末段提示 / 空态或 Failed 拒入。 */
enum class ReadinghourglassMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** elapsed 超出总时长被钳回 [0, totalMin]。 */
    CLAMPED,

    /** topRatio < 0.15，进入末段提示。 */
    NEARLYOUT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,
}

/** 宿主四态：Ready / Degraded（有 clamped / nearlyOut）/ Empty（未设总时长）/ Failed。 */
enum class ReadinghourglassStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
