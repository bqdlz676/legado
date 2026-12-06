package io.legado.app.core.host.shelvesconcheon

/**
 * 檐下垫圈（escutcheon）纯数据模型（为什么这样做：把落座深度与环数折算成落座状态与
 * 环上荷载的不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他
 * host 子包互不 import）。
 *
 * 判据对照（规则收口在 [ShelvesconcheonHost]）：
 * - ① seatDepth ∈ [0, 1]，越界钳回并计 clamped。
 * - ② ringCount ∈ [1, 8]，越界钳回并计 clamped。
 * - ③ 每次 Seat 且已落座时 ringLoad +1；首次落座不增荷载。
 * - ④ ringLoad > ringCount 判 Overloaded（严格大于）。
 * - ⑤ 同 depth / 同 count / 同 stage 再入幂等，ringLoad 不变。
 * - ⑥ 四态 Idle / Seated / Overloaded / Unseated 穷尽。
 */

/**
 * 垫圈规格（不可变，外部只读）。
 *
 * @property seatDepth 落座深度，归一到 [0, 1]（判据①）。
 * @property ringCount 环数，钳到 [1, 8]（判据②）。
 */
data class EscutcheonSpec(
    val seatDepth: Float,
    val ringCount: Int,
)

/**
 * 垫圈状态快照（不可变，外部只读）。
 *
 * @property spec 当前垫圈规格；未落座时两维取构造入参钳制后的值（判据⑥ Idle 口径）。
 * @property seated 当前是否落座；Unseat 后置 false（判据⑥ Unseated 口径）。
 * @property ringLoad 环上累计荷载，落座且已落座时 +1（判据③），幂等再入不增（判据⑤）。
 */
data class EscutcheonState(
    val spec: EscutcheonSpec,
    val seated: Boolean,
    val ringLoad: Int,
)

/** 事件封闭集合：垫圈侧发动作，深度 / 环数钳制与荷载判定规则收口在 [ShelvesconcheonHost]。 */
sealed interface EscutcheonEvent {

    /** 落座；depth 钳到 [0, 1]，同 depth 同 count 同 stage 幂等（判据①⑤）。 */
    data class Seat(val depth: Float) : EscutcheonEvent

    /** 起身；落座状态置 false，荷载保留（判据⑥ Unseated）。 */
    data object Unseat : EscutcheonEvent

    /** 设环数；count 钳到 [1, 8]，同 count 同 depth 同 stage 幂等（判据②⑤）。 */
    data class SetRings(val count: Int) : EscutcheonEvent

    /** 复位到 Idle；累计统计不清零。 */
    data object Reset : EscutcheonEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 超载 / 同参幂等 / 拒入 / 非有限输入进 INVALID。 */
enum class EscutcheonMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 深度或环数越界被钳回。 */
    CLAMPED,

    /** ringLoad 严格大于 ringCount，判超载。 */
    OVERLOADED,

    /** 连续同参同 stage，状态与 ringLoad 未改。 */
    IDEMPOTENT,

    /** 拒入路径上被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入未进入判定。 */
    INVALID,
}

/** 宿主四态：Idle（未落座）/ Seated（落座未超载）/ Overloaded（荷载超环数）/ Unseated（落座后起身）。 */
enum class EscutcheonStage {
    Idle,
    Seated,
    Overloaded,
    Unseated,
}
