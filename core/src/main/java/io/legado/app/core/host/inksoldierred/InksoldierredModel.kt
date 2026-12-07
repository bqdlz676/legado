package io.legado.app.core.host.inksoldierred

/**
 * 军服红（soldier red）纯数据模型（为什么这样做：把菘蓝份、明矾比与折算出的色泽均匀度 /
 * 是否花斑收口成不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 军服红规格（不可变，外部只读）。
 *
 * @property woadParts 菘蓝份数，钳到 [0, 18]，越界计 clamped（判据①）。
 * @property alumRatio 明矾比例，钳到 [0, 1]，越界计 clamped（判据②）。
 */
data class SoldierredSpec(
    val woadParts: Int,
    val alumRatio: Float,
)

/**
 * 军服红状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property evenness 色泽均匀度 = 菘蓝份/18×0.65 + 明矾比×0.35，取 min(1) 后钳到 [0,1]（判据③）。
 * @property blotchy 是否花斑；明矾比 > 0.8f 时 blotchy=true，计 blotchy（判据④）。
 */
data class SoldierredState(
    val spec: SoldierredSpec,
    val evenness: Float,
    val blotchy: Boolean,
)

/** 事件封闭集合：军服红侧发动作，钳制、花斑与幂等校验规则收口在 [InksoldierredHost]。 */
sealed interface SoldierredEvent {

    /** 设菘蓝份数；钳到 [0, 18]，越界计 clamped（判据①）。 */
    data class SetWoad(val n: Int) : SoldierredEvent

    /** 设明矾比例；钳到 [0, 1]，NaN / 无穷大落 Failed（判据②）。 */
    data class SetAlum(val v: Float) : SoldierredEvent

    /** 复位到未设菘蓝份态；累计统计不清零。 */
    data object Reset : SoldierredEvent
}

/** 本包内收口标记：常规接受 / 双向钳制 / 花斑 / 同值幂等 / 被拒 / 非法输入。 */
enum class SoldierredMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 菘蓝份或明矾比越界被钳回区间。 */
    CLAMPED,

    /** 明矾比 > 0.8f，染色不匀判花斑。 */
    BLOTCHY,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设菘蓝份 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / blotchy）/ Empty（未设菘蓝份）/ Failed。 */
enum class SoldierredStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
