package io.legado.app.core.host.inkpatina

/**
 * 墨锈纯数据模型（为什么这样做：把陈化年数与氧化度折算成包浆厚薄与是否蚀穿的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 墨锈规格（不可变，外部只读）。
 *
 * @property agingYears 陈化年数，钳到 [0, 200]（判据①）。
 * @property oxidizeRatio 氧化度，钳到 [0, 1]（判据②）。
 */
data class PatinaSpec(
    val agingYears: Int,
    val oxidizeRatio: Float,
)

/**
 * 墨锈状态快照（不可变，外部只读）。
 *
 * @property spec 当前墨锈规格；未设年数时年数恒 0、氧化度恒 0（判据⑥ Empty 口径）。
 * @property patinaDepth 包浆厚度，按判据③折算并钳到 [0, 1]。
 * @property eroded 氧化度 > 0.9 且年数 > 150 判为蚀穿（判据④）。
 */
data class PatinaState(
    val spec: PatinaSpec,
    val patinaDepth: Float,
    val eroded: Boolean,
)

/** 事件封闭集合：墨锈发动作，年数 / 氧化度规则收口在 [InkpatinaHost]。 */
sealed interface InkpatinaEvent {

    /** 设陈化年数；越界钳到 [0, 200]，连续同年数同氧化度幂等（判据①⑤）。 */
    data class SetYears(val y: Int) : InkpatinaEvent

    /** 设氧化度；越界钳到 [0, 1]，连续同氧化度同年数幂等（判据②⑤）。 */
    data class SetOxidize(val r: Float) : InkpatinaEvent

    /** 复位到未设年数态；累计统计不清零。 */
    data object Reset : InkpatinaEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 蚀穿 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkpatinaMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 年数或氧化度越界被钳回区间。 */
    CLAMPED,

    /** 氧化度 > 0.9 且年数 > 150，判为蚀穿。 */
    ERODED,

    /** 连续同年数同氧化度，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / eroded）/ Empty（未设年数）/ Failed。 */
enum class InkpatinaStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
