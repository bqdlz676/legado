package io.legado.app.core.host.shelfscotia5

/**
 * 凹弧线脚（scotia）纯数据模型。
 * 为什么这样做：把弧深（channel）与唇厚（lip，毫米）收口成不可变快照，阴影层次与
 * 夹窄判定由 Host 归一后回填；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与
 * core/host 其他子包互不 import。
 */

/**
 * 凹弧线脚规格（不可变，外部只读）。
 *
 * @property channelMm 弧深毫米数，钳到 [4, 60]，越界计 clamped（判据①）。
 * @property lipMm 唇厚毫米数，钳到 [6, 50]，越界计 clamped（判据②）。
 */
data class Scotia5Spec(
    val channelMm: Int,
    val lipMm: Int,
)

/**
 * 凹弧线脚状态快照（不可变，外部只读）。
 *
 * @property spec 当前弧深与唇厚；未设弧深时为 Empty（判据⑥）。
 * @property shadow 阴影层次 = min(1, 弧深/60×0.55 + 唇厚/50×0.45)，钳到 [0,1]（判据③）。
 * @property pinched 是否夹窄；弧深严格小于 12mm 时为 true（判据④）。
 */
data class Scotia5State(
    val spec: Scotia5Spec,
    val shadow: Float,
    val pinched: Boolean,
)

/** 事件封闭集合：设弧深 / 设唇厚 / 复位；钳制、夹窄与幂等规则收口在 [Shelfscotia5Host]。 */
sealed interface Shelfscotia5Event {

    /** 设弧深毫米数；钳到 [4, 60]，越界计 clamped（判据①）。 */
    data class SetChannel(val mm: Int) : Shelfscotia5Event

    /** 设唇厚毫米数；钳到 [6, 50]，越界计 clamped（判据②）。 */
    data class SetLip(val mm: Int) : Shelfscotia5Event

    /** 复位到未设弧深态；累计统计不清零。 */
    data object Reset : Shelfscotia5Event
}

/** 本包内收口标记：常规接受 / 弧深或唇厚钳制 / 夹窄触发 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class Shelfscotia5Mark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 弧深或唇厚越界被钳回区间。 */
    CLAMPED,

    /** 弧深严格小于 12mm，线脚夹窄。 */
    PINCHED,

    /** 连续相同 (channelMm, lipMm)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 输入非法，状态机进 Failed（本包入参为 Int，此标记不可达）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / pinched）/ Empty（未设弧深）/ Failed。 */
enum class Shelfscotia5Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
