package io.legado.app.core.host.inkfiligree

/**
 * 墨镂纯数据模型（为什么这样做：把镂空孔数与墨丝细度折算成精微度与是否破碎的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 镂饰规格（不可变，外部只读）。
 *
 * @property openworkCount 镂空孔数，钳到 [4, 40]（判据①）。
 * @property inkThreadFineness 墨丝细度，钳到 [0, 1]（判据②）。
 */
data class FiligreeSpec(
    val openworkCount: Int,
    val inkThreadFineness: Float,
)

/**
 * 镂饰状态快照（不可变，外部只读）。
 *
 * @property spec 当前镂饰规格；未设镂空时孔数恒 0、细度恒 0（判据⑥ Empty 口径）。
 * @property intricacy 精微度，按判据③折算并钳到 [0, 1]。
 * @property fractured 墨丝细度 < 0.15 判为破碎（判据④）。
 */
data class FiligreeState(
    val spec: FiligreeSpec,
    val intricacy: Float,
    val fractured: Boolean,
)

/** 事件封闭集合：墨镂发动作，镂空孔数 / 墨丝细度规则收口在 [InkfiligreeHost]。 */
sealed interface InkfiligreeEvent {

    /** 设镂空孔数；越界钳到 [4, 40]，连续同孔数同细度幂等（判据①⑤）。 */
    data class SetOpenwork(val n: Int) : InkfiligreeEvent

    /** 设墨丝细度；越界钳到 [0, 1]，连续同细度同孔数幂等（判据②⑤）。 */
    data class SetFineness(val f: Float) : InkfiligreeEvent

    /** 复位到未设镂空态；累计统计不清零。 */
    data object Reset : InkfiligreeEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 破碎 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkfiligreeMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 孔数或细度越界被钳回区间。 */
    CLAMPED,

    /** 墨丝细度 < 0.15，判为破碎。 */
    FRACTURED,

    /** 连续同孔数同细度，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / fractured）/ Empty（未设镂空）/ Failed。 */
enum class InkfiligreeStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
