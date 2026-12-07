package io.legado.app.core.host.inkbonewhite2

/**
 * 骨白（bone white）纯数据模型。
 * 为什么这样做：把灰份与石灰比折算成象牙调与是否粉化的不可变快照，象牙调折算与
 * 粉化判定由 Host 归一后回填；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与
 * core/host 其他子包互不 import。类型名带 2 以避让已占用的 inkbonewhite 名位。
 */

/**
 * 骨白规格（不可变，外部只读）。
 *
 * @property ash 灰份，钳到 [0, 20]，越界计 clamped（判据①）。
 * @property limeRatio 石灰比，钳到 [0, 1]，越界计 clamped（判据②）。
 */
data class Bonewhite2Spec(
    val ash: Int,
    val limeRatio: Float,
)

/**
 * 骨白状态快照（不可变，外部只读）。
 *
 * @property spec 当前灰份与石灰比；未设灰份时为 Empty（判据⑥）。
 * @property ivory 象牙调 = min(1, 灰份/20×0.6 + 石灰比×0.4)，钳到 [0,1]（判据③）。
 * @property chalky 是否粉化；石灰比严格大于 0.86f 时为 true（判据④）。
 */
data class Bonewhite2State(
    val spec: Bonewhite2Spec,
    val ivory: Float,
    val chalky: Boolean,
)

/** 事件封闭集合：设灰份 / 设石灰比 / 复位；钳制、粉化与幂等规则收口在 [Inkbonewhite2Host]。 */
sealed interface Inkbonewhite2Event {

    /** 设灰份；钳到 [0, 20]，越界计 clamped（判据①）。 */
    data class SetAsh(val n: Int) : Inkbonewhite2Event

    /** 设石灰比；钳到 [0, 1]，NaN / ±Inf 落 Failed 计 INVALID（判据②）。 */
    data class SetLime(val v: Float) : Inkbonewhite2Event

    /** 复位到未设灰份态；累计统计不清零。 */
    data object Reset : Inkbonewhite2Event
}

/** 本包内收口标记：常规接受 / 灰份或石灰比钳制 / 粉化触发 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class Inkbonewhite2Mark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 灰份或石灰比越界被钳回区间。 */
    CLAMPED,

    /** 石灰比严格大于 0.86f，判为粉化。 */
    CHALKY,

    /** 连续相同 (ash, limeRatio)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / chalky）/ Empty（未设灰份）/ Failed。 */
enum class Inkbonewhite2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
