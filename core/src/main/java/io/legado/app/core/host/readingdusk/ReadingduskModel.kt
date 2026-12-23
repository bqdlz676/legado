package io.legado.app.core.host.readingdusk

/**
 * 黄昏纯数据模型（为什么这样做：把傍晚阅读的日落时刻与当前分钟折算的活动色温、结束标记
 * 收口成不可变快照；适用条件：纯 JVM 调度层，不取系统时钟，本包与其他 host 子包互不 import）。
 */

/**
 * 黄昏规格（不可变，外部只读）。
 *
 * @property duskMinute 日落时刻（一天内分钟数），钳到 [960, 1380]（16:00–23:00），越界计 clamped（判据①）。
 * @property nowMinute 当前分钟数，归一化到 [0, 1440)，越界取模回绕计 wrapped（判据②）。
 */
data class DuskSpec(
    val duskMinute: Int,
    val nowMinute: Int,
)

/**
 * 黄昏状态快照（不可变，外部只读）。
 *
 * @property spec 当前黄昏规格。
 * @property warmth 活动色温：日落前 60 分钟由 0 升到 0.55，日落后 40 分钟由 0.55 降到 0.1，钳到 [0.1, 0.55]（判据③）。
 * @property ended 当前分钟超过日落后 40 分钟为 true，计 ended（判据④）。
 */
data class DuskState(
    val spec: DuskSpec,
    val warmth: Float,
    val ended: Boolean,
)

/** 事件封闭集合：阅读侧发动作，日落钳制、分钟回绕与色温判定规则收口在 [ReadingduskHost]。 */
sealed interface ReadingduskEvent {

    /** 设日落时刻；钳到 [960, 1380]，越界计 clamped（判据①）。 */
    data class SetDusk(val minute: Int) : ReadingduskEvent

    /** 推进当前分钟；越界取模回绕计 wrapped（判据②）。 */
    data class Tick(val nowMinute: Int) : ReadingduskEvent

    /** 复位到未设日落态；累计统计不清零。 */
    data object Reset : ReadingduskEvent
}

/** 本包内收口标记：常规接受 / 日落钳制 / 分钟回绕 / 已结束 / 日落前空闲 / 空态拒入 / 重复幂等。 */
enum class ReadingduskMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 日落时刻越界被钳回 [960, 1380]。 */
    CLAMPED,

    /** 当前分钟越界，按 1440 取模回绕。 */
    WRAPPED,

    /** 已超过日落后 40 分钟，黄昏段结束。 */
    ENDED,

    /** 早于日落前一小时，色温恒 0。 */
    IDLE,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 连续相同输入，重复事件幂等不改状态。 */
    IDEMPOTENT,
}

/** 宿主四态：Ready / Degraded（有 clamped / wrapped / ended）/ Empty（未设日落）/ Failed。 */
enum class ReadingduskStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
