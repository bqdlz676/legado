package io.legado.app.core.host.readingcellarium

/**
 * 阅读酒窖藏书纯数据模型（为什么这样做：把架数与窖温差折算成陈年安定感与是否霉湿的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 酒窖规格（不可变，外部只读）。
 *
 * @property rackCount 藏书架数，钳到 [2, 60]（判据①）。
 * @property cellarTempC 窖温（℃），钳到 [2, 24]（判据②）。
 */
data class CellariumSpec(
    val rackCount: Int,
    val cellarTempC: Float,
)

/**
 * 酒窖状态快照（不可变，外部只读）。
 *
 * @property spec 当前酒窖规格；未设架数时架数恒 0、窖温 0（判据⑥ Empty 口径）。
 * @property calm 陈年安定感归一值，钳到 [0, 1]（判据③）。
 * @property musty 窖温严格大于 20 时判为霉湿（判据④）。
 */
data class CellariumState(
    val spec: CellariumSpec,
    val calm: Float,
    val musty: Boolean,
)

/** 事件封闭集合：酒窖藏书发动作，窖藏规则收口在 [ReadingcellariumHost]。 */
sealed interface ReadingcellariumEvent {

    /** 设藏书架数；越界钳到 [2, 60]，连续同架数同窖温幂等（判据①⑤）。 */
    data class SetRacks(val n: Int) : ReadingcellariumEvent

    /** 设窖温；越界钳到 [2, 24]，连续同窖温同架数幂等（判据②⑤）。 */
    data class SetTemp(val t: Float) : ReadingcellariumEvent

    /** 复位到未设架数态；累计统计不清零。 */
    data object Reset : ReadingcellariumEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 霉湿 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingcellariumMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 架数或窖温越界被钳回。 */
    CLAMPED,

    /** 窖温超闸门，窖藏判霉湿。 */
    MUSTY,

    /** 连续同架数同窖温，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / musty）/ Empty（未设架数）/ Failed。 */
enum class ReadingcellariumStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
