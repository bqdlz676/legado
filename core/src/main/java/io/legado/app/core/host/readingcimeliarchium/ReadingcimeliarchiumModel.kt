package io.legado.app.core.host.readingcimeliarchium

/**
 * 珍藏库纯数据模型（为什么这样做：把珍本数与温湿控制档折算成长储安全度与是否受潮的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 珍藏库规格（不可变，外部只读）。
 *
 * @property rareVolumes 珍本数，钳到 [1, 300]（判据①）。
 * @property climateTier 温湿控制档，钳到 [1, 5]（判据②）。
 */
data class CimeliarchiumSpec(
    val rareVolumes: Int,
    val climateTier: Int,
)

/**
 * 珍藏库状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；未设珍本时珍本数恒 1、控制档恒 1（判据⑥ Empty 口径）。
 * @property safety 长储安全度，按判据③折算并钳到 [0, 1]。
 * @property damp 控制档 < 2 判为受潮（判据④）。
 */
data class CimeliarchiumState(
    val spec: CimeliarchiumSpec,
    val safety: Float,
    val damp: Boolean,
)

/** 事件封闭集合：珍藏库发动作，珍本 / 温湿档规则收口在 [ReadingcimeliarchiumHost]。 */
sealed interface ReadingcimeliarchiumEvent {

    /** 设珍本数；越界钳到 [1, 300]，连续同参幂等（判据①⑤）。 */
    data class SetVolumes(val n: Int) : ReadingcimeliarchiumEvent

    /** 设温湿控制档；越界钳到 [1, 5]，连续同参幂等（判据②⑤）。 */
    data class SetClimate(val t: Int) : ReadingcimeliarchiumEvent

    /** 复位到未设珍本态；累计统计不清零。 */
    data object Reset : ReadingcimeliarchiumEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 受潮 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingcimeliarchiumMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 珍本数或控制档越界被钳回区间。 */
    CLAMPED,

    /** 控制档 < 2，判为受潮。 */
    DAMP,

    /** 连续同参，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限输入进 Failed（本包纯 Int 输入，保留待壳层异常收口）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / damp）/ Empty（未设珍本）/ Failed。 */
enum class ReadingcimeliarchiumStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
