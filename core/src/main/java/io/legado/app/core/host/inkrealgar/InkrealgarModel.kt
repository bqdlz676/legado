package io.legado.app.core.host.inkrealgar

/**
 * 雄黄墨纯数据模型（为什么这样做：把雄黄量与酒研比折算成橙红明度与是否析晶的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 雄黄墨规格（不可变，外部只读）。
 *
 * @property realgarG 雄黄量（g），钳到 [0, 60]（判据①）。
 * @property wineRatio 酒研比，钳到 [0, 1]（判据②）。
 */
data class RealgarSpec(
    val realgarG: Float,
    val wineRatio: Float,
)

/**
 * 雄黄墨状态快照（不可变，外部只读）。
 *
 * @property spec 当前雄黄墨规格；未设雄黄量时雄黄 0、酒研比 0（判据⑥ Empty 口径）。
 * @property brightness 橙红明度归一值，钳到 [0, 1]（判据③）。
 * @property crystallized 酒研比严格小于 0.15 时判为析晶（判据④）。
 */
data class RealgarState(
    val spec: RealgarSpec,
    val brightness: Float,
    val crystallized: Boolean,
)

/** 事件封闭集合：雄黄墨发动作，明度规则收口在 [InkrealgarHost]。 */
sealed interface InkrealgarEvent {

    /** 设雄黄量；越界钳到 [0, 60]，连续同雄黄同酒研比幂等（判据①⑤）。 */
    data class SetRealgar(val g: Float) : InkrealgarEvent

    /** 设酒研比；越界钳到 [0, 1]，连续同酒研比同雄黄幂等（判据②⑤）。 */
    data class SetWine(val r: Float) : InkrealgarEvent

    /** 复位到未设雄黄量态；累计统计不清零。 */
    data object Reset : InkrealgarEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 析晶 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkrealgarMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 雄黄量或酒研比越界被钳回。 */
    CLAMPED,

    /** 酒研比过低，墨液判析晶。 */
    CRYSTALLIZED,

    /** 连续同雄黄同酒研比，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / crystallized）/ Empty（未设雄黄）/ Failed。 */
enum class InkrealgarStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
