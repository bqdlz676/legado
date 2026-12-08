package io.legado.app.core.host.bleedspread

/**
 * 渗化纯数据模型（为什么这样做：墨量与纸吸水性折算成渗化半径、整数平方面积与糊字判定的
 * 不可变快照；适用条件：纯 JVM 调度层，只收整数，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 渗化输入规格（不可变，外部只读）。
 *
 * @property ink 墨量，口径区间 [0, 1000]（判据①）。
 * @property absorbency 纸吸水性，口径区间 [0, 1000]（判据②）。
 */
data class SpreadSpec(
    val ink: Int,
    val absorbency: Int,
)

/**
 * 渗化结果快照（不可变，外部只读）。
 *
 * @property spec 当前输入规格；未设墨量时墨量恒 0、吸水性恒 0（判据⑥ Empty 口径）。
 * @property radius 渗化半径（整数，按墨量 × 吸水性 / 40000 取整，判据③）。
 * @property area 渗化面积（整数平方近似：半径² × 314 / 100，判据④）。
 * @property blurred 半径达到糊字闸门 10 即糊字（判据⑤）。
 */
data class SpreadState(
    val spec: SpreadSpec,
    val radius: Int,
    val area: Int,
    val blurred: Boolean,
)

/** 事件封闭集合：渗化发动作，墨量 / 吸水性折算规则收口在 [BleedspreadHost]。 */
sealed interface SpreadEvent {

    /** 设墨量；越界钳到 [0, 1000]，连续同墨量同吸水性幂等（判据①⑤）。 */
    data class SetInk(val ink: Int) : SpreadEvent

    /** 设纸吸水性；越界钳到 [0, 1000]，连续同吸水性同墨量幂等（判据②⑤）。 */
    data class SetAbsorbency(val absorbency: Int) : SpreadEvent

    /** 主动置坏：上游给出无法收口的输入，进 Failed 态。 */
    data class Invalidate(val reason: String) : SpreadEvent

    /** 复位到未设墨量态；累计统计不清零。 */
    data object Reset : SpreadEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 糊字 / 同参幂等 / 空态拒入 / 置坏进 Failed。 */
enum class SpreadMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 墨量或吸水性越界被钳回区间。 */
    CLAMPED,

    /** 半径达到糊字闸门，判为糊字。 */
    BLURRED,

    /** 连续同墨量同吸水性，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 主动置坏进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / blurred）/ Empty（未设墨量）/ Failed。 */
enum class SpreadStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
