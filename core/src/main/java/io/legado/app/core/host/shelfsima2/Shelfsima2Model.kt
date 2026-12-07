package io.legado.app.core.host.shelfsima2

/**
 * 反曲线（sima）纯数据模型。
 * 为什么这样做：把起翘高与出挑长收口成不可变快照，曲线柔和度与生硬判定由
 * Host 归一后回填；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与
 * core/host 其他子包互不 import。
 */

/**
 * 反曲线规格（不可变，外部只读）。
 *
 * @property liftMm 起翘高（mm），钳到 [0, 90]，越界计 clamped（判据①）。
 * @property overhangMm 出挑长（mm），钳到 [10, 260]，越界计 clamped（判据②）。
 */
data class Shelfsima2Spec(
    val liftMm: Int,
    val overhangMm: Int,
)

/**
 * 反曲线状态快照（不可变，外部只读）。
 *
 * @property spec 当前起翘高与出挑长；未设起翘时为 Empty（判据⑥）。
 * @property softness 柔和度 = min(1, 起翘/90×0.6 + 出挑/260×0.4)，钳到 [0,1]（判据③）。
 * @property harsh 是否生硬；起翘×4 < 出挑长时为 true（判据④）。
 */
data class Shelfsima2State(
    val spec: Shelfsima2Spec,
    val softness: Float,
    val harsh: Boolean,
)

/** 事件封闭集合：设起翘 / 设出挑 / 复位；钳制、生硬与幂等规则收口在 [Shelfsima2Host]。 */
sealed interface Shelfsima2Event {

    /** 设起翘高（mm）；越界钳到 [0, 90]，计 clamped（判据①）。 */
    data class SetLift(val mm: Int) : Shelfsima2Event

    /** 设出挑长（mm）；越界钳到 [10, 260]，计 clamped（判据②）。 */
    data class SetOverhang(val mm: Int) : Shelfsima2Event

    /** 复位到未设起翘态；累计统计不清零。 */
    data object Reset : Shelfsima2Event
}

/** 本包内收口标记：常规接受 / 起翘或出挑钳制 / 生硬触发 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class Shelfsima2Mark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 起翘或出挑越界被钳回。 */
    CLAMPED,

    /** 触发生硬判定（起翘×4 < 出挑长）。 */
    HARSH,

    /** 连续相同 (liftMm, overhangMm)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 输入非法，状态机进 Failed。 */
    FAILED_INPUT,
}

/** 宿主四态：Ready / Degraded（有 clamped / harsh）/ Empty（未设起翘）/ Failed。 */
enum class Shelfsima2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
