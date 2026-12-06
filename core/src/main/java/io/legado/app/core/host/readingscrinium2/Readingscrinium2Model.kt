package io.legado.app.core.host.readingscrinium2

/**
 * 书匣室纯数据模型（为什么这样做：把匣容与封缄等级折算成在册匣数与当前封缄度的不可变快照；
 * 适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 书匣室规格（不可变，外部只读）。
 *
 * @property capsuleCount 匣容（可藏书匣上限），钳到 [1, 80]（判据①）。
 * @property sealLevel 封缄等级归一值，钳到 [0, 1]（判据②）。
 */
data class ScriniumSpec(
    val capsuleCount: Int,
    val sealLevel: Float,
)

/**
 * 书匣室状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；构造入参越界在 Host 入口钳回区间。
 * @property capsules 当前在册匣数；Store 封顶匣容，Reset 落地 0（判据③）。
 * @property seal 当前封缄度；SetSeal 一次落定。
 */
data class ScriniumState(
    val spec: ScriniumSpec,
    val capsules: Int,
    val seal: Float,
)

/** 事件封闭集合：书匣室发动作，入匣 / 启封 / 封缄 / 复位规则收口在 [Readingscrinium2Host]。 */
sealed interface Readingscrinium2Event {

    /** 入匣：在册匣数 +1，封顶匣容（判据③）。 */
    data object Store : Readingscrinium2Event

    /** 启封：仅 Sealed 态可启入 Opened，其余态拒入（判据⑥）。 */
    data object Unseal : Readingscrinium2Event

    /** 设封缄度；越界钳到 [0, 1]，连续同参幂等（判据②⑤）。 */
    data class SetSeal(val s: Float) : Readingscrinium2Event

    /** 复位到构造初始规格；在册匣数落地 0，累计统计不清零。 */
    data object Reset : Readingscrinium2Event
}

/** 本包内收口标记：常规接受 / 越界钳制 / 满匣封缄 / 同参幂等 / 空态拒入 / 非有限输入进 INVALID。 */
enum class ScriniumMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 封缄度越界被钳回区间。 */
    CLAMPED,

    /** 入匣后在册匣数达到匣容，判为满匣封缄。 */
    SEALED,

    /** 连续同参，状态未改。 */
    IDEMPOTENT,

    /** 空态 / 非法下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 INVALID。 */
    INVALID,
}

/** 宿主四态：Empty（空匣未藏）/ Stored（已藏未满）/ Sealed（满匣封缄）/ Opened（已启封）。 */
enum class ScriniumStage {
    Empty,
    Stored,
    Sealed,
    Opened,
}
