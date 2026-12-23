package io.legado.app.core.host.readingdawn

/**
 * 晨读纯数据模型（为什么这样做：把日出时刻与当前分钟对应的暖色占比收口成不可变快照；
 * 适用条件：纯 JVM 调度层，不持有时钟 / 平台类型，本包与 core/host 其他子包互不 import）。
 */

/**
 * 晨读规格（不可变，外部只读）。
 *
 * @property dawnMinute 日出时刻（当日分钟），钳到 [240, 660]（4:00–11:00），越界计 clamped（判据①）。
 * @property nowMinute 当前分钟（归一化到 [0, 1440)），越界按取模回绕计 wrapped（判据②）。
 */
data class DawnSpec(
    val dawnMinute: Int,
    val nowMinute: Int,
)

/**
 * 晨读状态快照（不可变，外部只读）。
 *
 * @property spec 当前日出时刻与当前分钟；未设日出时为 Empty（判据⑥）。
 * @property warmth 暖色占比，日出后 90 分钟内从 0.65 线性降到 0，钳到 [0, 0.65]（判据③）。
 * @property done 超过日出后 90 分钟置 true，计 finished（判据⑤）。
 */
data class DawnState(
    val spec: DawnSpec,
    val warmth: Float,
    val done: Boolean,
)

/** 事件封闭集合：设日出 / 推进当前分钟 / 复位；钳制、回绕与渐变规则收口在 [ReadingdawnHost]。 */
sealed interface ReadingdawnEvent {

    /** 设日出时刻（当日分钟）；钳到 [240, 660]，计 clamped（判据①）。 */
    data class SetDawn(val min: Int) : ReadingdawnEvent

    /** 推进到当前分钟；归一化到 [0, 1440)，越界取模回绕计 wrapped（判据②）。 */
    data class Tick(val nowMinute: Int) : ReadingdawnEvent

    /** 复位到未设日出态；累计统计不清零。 */
    data object Reset : ReadingdawnEvent
}

/** 本包内收口标记：常规接受 / 日出钳制 / 分钟回绕 / 日出前 / 渐变结束 / 拒入 / 非法输入。 */
enum class ReadingdawnMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 日出时刻越界钳到 [240, 660]。 */
    CLAMPED,

    /** 当前分钟越界，按取模回绕到 [0, 1440)。 */
    WRAPPED,

    /** 当前分钟早于日出，暖色恒 0。 */
    PREDOWN,

    /** 超过日出后 90 分钟，渐变结束。 */
    FINISHED,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 输入非法，状态机进 Failed。 */
    FAILED_INPUT,
}

/** 宿主四态：Ready / Degraded（有 clamped / wrapped / preDawn）/ Empty（未设日出）/ Failed。 */
enum class ReadingdawnStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
