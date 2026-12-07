package io.legado.app.core.host.shelfvolute3

/**
 * 涡卷饰（volute）纯数据模型。
 * 为什么这样做：把卷绕圈数与进深（毫米）收口成不可变快照，卷曲度与松脱判定由
 * Host 归一后回填；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与
 * core/host 其他子包互不 import。
 */

/**
 * 涡卷饰规格（不可变，外部只读）。
 *
 * @property turns 卷绕圈数，钳到 [1, 8]，越界计 clamped（判据①）。
 * @property depthMm 进深毫米数，钳到 [10, 120]，越界计 clamped（判据②）。
 */
data class Volute3Spec(
    val turns: Int,
    val depthMm: Int,
)

/**
 * 涡卷饰状态快照（不可变，外部只读）。
 *
 * @property spec 当前圈数与进深；未设圈数时为 Empty（判据⑥）。
 * @property coil 卷曲度 = min(1, 圈数/8×0.55 + 进深/120×0.45)，钳到 [0,1]（判据③）。
 * @property loose 是否松脱；圈数严格小于 3 时为 true（判据④）。
 */
data class Volute3State(
    val spec: Volute3Spec,
    val coil: Float,
    val loose: Boolean,
)

/** 事件封闭集合：设圈数 / 设进深 / 复位；钳制、松脱与幂等规则收口在 [Shelfvolute3Host]。 */
sealed interface Shelfvolute3Event {

    /** 设卷绕圈数；钳到 [1, 8]，越界计 clamped（判据①）。 */
    data class SetTurns(val n: Int) : Shelfvolute3Event

    /** 设进深毫米数；钳到 [10, 120]，越界计 clamped（判据②）。 */
    data class SetDepth(val mm: Int) : Shelfvolute3Event

    /** 复位到未设圈数态；累计统计不清零。 */
    data object Reset : Shelfvolute3Event
}

/** 本包内收口标记：常规接受 / 圈数或进深钳制 / 松脱触发 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class Shelfvolute3Mark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 圈数或进深越界被钳回区间。 */
    CLAMPED,

    /** 圈数严格小于 3，涡卷松脱。 */
    LOOSE,

    /** 连续相同 (turns, depthMm)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 输入非法，状态机进 Failed（本包入参为 Int，此标记不可达）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / loose）/ Empty（未设圈数）/ Failed。 */
enum class Shelfvolute3Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
