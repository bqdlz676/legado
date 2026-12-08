package io.legado.app.core.host.brightauto

/**
 * 昼夜色温自动调度纯数据模型（纯 JVM 整数计算，不做渲染、不碰系统时钟）。
 *
 * 本包收口：日出日落分钟数与当前分钟，判定是否处于夜间时段、给出建议色温 0–1000 与
 * 过渡进度 0–100。时间一律以 `minuteOfDay: Int` 与 `nowMs: Long` 入参，宿主不自取时钟。
 * 不持有平台类型，事件、标记、状态独立声明，不引用其他 host 包。
 */

/**
 * 调度输出快照（不可变，外部只读）。
 *
 * @property sunrise 日出分钟数，合法域 [0, 1439]。
 * @property sunset 日落分钟数，合法域 [0, 1439]，且大于日出。
 * @property nowMinute 当前分钟数，合法域 [0, 1439]。
 * @property night 是否处于夜间时段。
 * @property warmth 建议色温，合法域 [0, 1000]；夜间偏暖取高值，白天取低值。
 * @property progress 过渡进度，合法域 [0, 100]；非过渡期为 0。
 * @property nowMs 壳层下发的时间基准，宿主不自行读取系统时钟。
 */
data class AutoState(
    val sunrise: Int,
    val sunset: Int,
    val nowMinute: Int,
    val night: Boolean,
    val warmth: Int,
    val progress: Int,
    val nowMs: Long,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [BrightautoHost]。 */
sealed interface BrightautoEvent {

    /** 下发日出 / 日落分钟数。 */
    data class SetSchedule(val sunrise: Int, val sunset: Int) : BrightautoEvent

    /** 下发当前分钟数与时间基准。 */
    data class SetNow(val nowMinute: Int, val nowMs: Long) : BrightautoEvent

    /** 复位到未初始化态。 */
    data object Reset : BrightautoEvent
}

/** 本包内收口标记：常规 / 被拒 / 非法 / 越界钳制 / 夜间 / 过渡期。 */
enum class BrightautoMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 时刻非法（越界或日出不早于日落），状态不变并进 Failed。 */
    INVALID,

    /** 当前分钟越界被钳在合法域内。 */
    CLAMPED,

    /** 处于夜间时段。 */
    NIGHT,

    /** 处于日出 / 日落过渡窗口内。 */
    TRANSITION,
}

/** 宿主四态：Ready / Degraded（钳制）/ Empty（日程或当前时刻未齐）/ Failed（携带 reason）。 */
sealed interface BrightautoStage {

    data object Ready : BrightautoStage

    data object Degraded : BrightautoStage

    data object Empty : BrightautoStage

    data object Failed : BrightautoStage
}
