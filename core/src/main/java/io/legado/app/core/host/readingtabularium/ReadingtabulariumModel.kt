package io.legado.app.core.host.readingtabularium

/**
 * 阅读档案库纯数据模型（为什么这样做：把柜列数与检索牌数折算成查档速率与是否积压的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 档案库规格（不可变，外部只读）。
 *
 * @property cabinetColumnCount 柜列数，钳到 [2, 40]（判据①）。
 * @property tagCount 检索牌数，钳到 [10, 4000]（判据②）。
 */
data class TabulariumSpec(
    val cabinetColumnCount: Int,
    val tagCount: Int,
)

/**
 * 档案库状态快照（不可变，外部只读）。
 *
 * @property spec 当前档案库规格；未设柜列时柜列恒 0、检索牌 0（判据⑥ Empty 口径）。
 * @property lookupRate 查档速率归一值，钳到 [0, 1]（判据③）。
 * @property backlogged 检索牌数 / 柜列数严格小于 40 时判为积压（判据④）。
 */
data class TabulariumState(
    val spec: TabulariumSpec,
    val lookupRate: Float,
    val backlogged: Boolean,
)

/** 事件封闭集合：阅读档案库发动作，查档速率规则收口在 [ReadingtabulariumHost]。 */
sealed interface ReadingtabulariumEvent {

    /** 设柜列数；越界钳到 [2, 40]，连续同柜列同检索牌幂等（判据①⑤）。 */
    data class SetColumns(val n: Int) : ReadingtabulariumEvent

    /** 设检索牌数；越界钳到 [10, 4000]，连续同检索牌同柜列幂等（判据②⑤）。 */
    data class SetTags(val t: Int) : ReadingtabulariumEvent

    /** 复位到未设柜列态；累计统计不清零。 */
    data object Reset : ReadingtabulariumEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 积压 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingtabulariumMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 柜列数或检索牌数越界被钳回。 */
    CLAMPED,

    /** 检索牌相对柜列不足，档案库判积压。 */
    BACKLOGGED,

    /** 连续同柜列同检索牌，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / backlogged）/ Empty（未设柜列）/ Failed。 */
enum class ReadingtabulariumStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
