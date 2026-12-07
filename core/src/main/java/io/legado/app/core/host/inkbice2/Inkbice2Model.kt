package io.legado.app.core.host.inkbice2

/**
 * 石绿（bice2）纯数据模型。
 * 为什么这样做：把石绿份与白比收口成不可变快照，鲜度与发粉判定由
 * Host 归一后回填；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与
 * core/host 其他子包互不 import。（`inkbice` 旧包已占，类型名带 2 后缀避让。）
 */

/**
 * 石绿规格（不可变，外部只读）。
 *
 * @property blueParts 石绿份，钳到 [0, 10]，越界计 clamped（判据①）。
 * @property whiteRatio 白比，钳到 [0, 1]，越界计 clamped（判据②）。
 */
data class Bice2Spec(
    val blueParts: Int,
    val whiteRatio: Float,
)

/**
 * 石绿状态快照（不可变，外部只读）。
 *
 * @property spec 当前石绿份与白比；未设石绿份时为 Empty（判据⑥）。
 * @property freshness 鲜度 = min(1, 石绿份/10×0.7 + (1−白比)×0.3)，钳到 [0,1]（判据③）。
 * @property powdery 是否发粉；白比严格大于 0.75 时为 true（判据④）。
 */
data class Bice2State(
    val spec: Bice2Spec,
    val freshness: Float,
    val powdery: Boolean,
)

/** 事件封闭集合：设石绿份 / 设白比 / 复位；钳制、发粉与幂等规则收口在 [Inkbice2Host]。 */
sealed interface Inkbice2Event {

    /** 设石绿份；钳到 [0, 10]，越界计 clamped（判据①）。 */
    data class SetBlue(val n: Int) : Inkbice2Event

    /** 设白比；钳到 [0, 1]，非有限浮点进 Failed（判据②）。 */
    data class SetWhite(val v: Float) : Inkbice2Event

    /** 复位到未设石绿份态；累计统计不清零。 */
    data object Reset : Inkbice2Event
}

/** 本包内收口标记：常规接受 / 石绿份或白比钳制 / 发粉触发 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class Inkbice2Mark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 石绿份或白比越界被钳回区间。 */
    CLAMPED,

    /** 白比严格大于 0.75，石绿发粉。 */
    POWDERY,

    /** 连续相同 (blueParts, whiteRatio)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / powdery）/ Empty（未设石绿份）/ Failed。 */
enum class Inkbice2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
