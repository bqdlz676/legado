package io.legado.app.core.host.shelfhelix

/**
 * 书架涡卷饰纯数据模型（为什么这样做：把螺距与卷数折算成缠绕密度与是否纠缠的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有书架 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 涡卷饰规格（不可变，外部只读）。
 *
 * @property pitchMm 螺距（毫米），钳到 [2, 40]（判据①）。
 * @property turnCount 卷数，钳到 [1, 12]（判据②）。
 */
data class HelixSpec(
    val pitchMm: Float,
    val turnCount: Int,
)

/**
 * 涡卷饰状态快照（不可变，外部只读）。
 *
 * @property spec 当前涡卷饰规格；未设螺距时螺距恒 2、卷数恒 1（判据⑥ Empty 口径）。
 * @property coilDensity 缠绕密度归一值，按判据③折算并钳到 [0, 1]。
 * @property tangled 缠绕密度严格大于 0.85 时判为纠缠（判据④）。
 */
data class HelixState(
    val spec: HelixSpec,
    val coilDensity: Float,
    val tangled: Boolean,
)

/** 事件封闭集合：涡卷饰发动作，螺距 / 卷数规则收口在 [ShelfhelixHost]。 */
sealed interface ShelfhelixEvent {

    /** 设螺距（毫米）；越界钳到 [2, 40]，连续同距同卷幂等（判据①⑤）。 */
    data class SetPitch(val p: Float) : ShelfhelixEvent

    /** 设卷数；越界钳到 [1, 12]，连续同卷同距幂等（判据②⑤）。 */
    data class SetTurns(val n: Int) : ShelfhelixEvent

    /** 复位到未设螺距态；累计统计不清零。 */
    data object Reset : ShelfhelixEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 纠缠 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfhelixMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 螺距或卷数越界被钳回区间。 */
    CLAMPED,

    /** 缠绕密度 > 0.85，判为纠缠。 */
    TANGLED,

    /** 连续同距同卷，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / tangled）/ Empty（未设螺距）/ Failed。 */
enum class ShelfhelixStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
