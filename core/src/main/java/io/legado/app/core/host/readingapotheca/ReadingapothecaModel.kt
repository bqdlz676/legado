package io.legado.app.core.host.readingapotheca

/**
 * 阅读货栈纯数据模型（为什么这样做：把储物格层与箱笼数折算成存取通顺度与是否积尘的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 阅读货栈规格（不可变，外部只读）。
 *
 * @property binTiers 储物格层，钳到 [1, 10]（判据①）。
 * @property chestCount 箱笼数，钳到 [0, 200]（判据②）。
 */
data class ApothecaSpec(
    val binTiers: Int,
    val chestCount: Int,
)

/**
 * 阅读货栈状态快照（不可变，外部只读）。
 *
 * @property spec 当前货栈规格；未设格层时层恒 1、箱笼恒 0（判据⑥ Empty 口径）。
 * @property access 存取通顺归一值，钳到 [0, 1]（判据③）。
 * @property dusty 箱笼数严格大于 150 时判积尘（判据④）。
 */
data class ApothecaState(
    val spec: ApothecaSpec,
    val access: Float,
    val dusty: Boolean,
)

/** 事件封闭集合：阅读货栈发动作，存取规则收口在 [ReadingapothecaHost]。 */
sealed interface ReadingapothecaEvent {

    /** 设储物格层；越界钳到 [1, 10]，连续同层同笼幂等（判据①⑤）。 */
    data class SetTiers(val n: Int) : ReadingapothecaEvent

    /** 设箱笼数；越界钳到 [0, 200]，连续同笼同层幂等（判据②⑤）。 */
    data class SetChests(val n: Int) : ReadingapothecaEvent

    /** 复位到未设格层态；累计统计不清零。 */
    data object Reset : ReadingapothecaEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 积尘 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingapothecaMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 格层或箱笼数越界被钳回。 */
    CLAMPED,

    /** 箱笼数落积尘闸门以内，货栈判积尘。 */
    DUSTY,

    /** 连续同层同笼，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed（本包预留收口，当前公共事件不可达）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / dusty）/ Empty（未设格层）/ Failed。 */
enum class ReadingapothecaStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
