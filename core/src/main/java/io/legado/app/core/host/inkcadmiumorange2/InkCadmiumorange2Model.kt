package io.legado.app.core.host.inkcadmiumorange2

/**
 * 镉橙（cadmium orange2）纯数据模型。
 * 为什么这样做：把装料与镉比收口成不可变快照，炽橙调与发浊判定由
 * Host 归一后回填；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与
 * core/host 其他子包互不 import。（`inkcadmiumorange` 旧包已占，类型名带 2 后缀避让。）
 */

/**
 * 镉橙规格（不可变，外部只读）。
 *
 * @property charge 装料，钳到 [0, 18]，越界计 clamped（判据①）。
 * @property cadmiumRatio 镉比，钳到 [0, 1]，非有限浮点进 Failed（判据②）。
 */
data class Cadmiumorange2Spec(
    val charge: Int,
    val cadmiumRatio: Float,
)

/**
 * 镉橙状态快照（不可变，外部只读）。
 *
 * @property spec 当前装料与镉比；未设装料时为 Empty（判据⑥）。
 * @property fiery 炽橙调 = min(1, 装料/18×0.6 + 镉比×0.4)，钳到 [0,1]（判据③）。
 * @property muddy 是否发浊；镉比严格大于 0.87 时为 true（判据④）。
 */
data class Cadmiumorange2State(
    val spec: Cadmiumorange2Spec,
    val fiery: Float,
    val muddy: Boolean,
)

/** 事件封闭集合：设装料 / 设镉比 / 复位；钳制、发浊与幂等规则收口在 [InkCadmiumorange2Host]。 */
sealed interface Inkcadmiumorange2Event {

    /** 设装料；钳到 [0, 18]，越界计 clamped（判据①）。 */
    data class SetCharge(val n: Int) : Inkcadmiumorange2Event

    /** 设镉比；钳到 [0, 1]，非有限浮点进 Failed（判据②）。 */
    data class SetCadmium(val v: Float) : Inkcadmiumorange2Event

    /** 复位到未设装料态；累计统计不清零。 */
    data object Reset : Inkcadmiumorange2Event
}

/** 本包内收口标记：常规接受 / 装料或镉比钳制 / 发浊触发 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class Inkcadmiumorange2Mark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 装料或镉比越界被钳回区间。 */
    CLAMPED,

    /** 镉比严格大于 0.87，镉橙发浊。 */
    MUDDY,

    /** 连续相同 (装料, 镉比)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / muddy）/ Empty（未设装料）/ Failed。 */
enum class Inkcadmiumorange2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
