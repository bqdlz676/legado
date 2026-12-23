package io.legado.app.core.host.shelfspine

/**
 * 书架书脊面纯数据模型（为什么这样做：把脊面间距与倾斜角折算成露脊识别率与难寻标记的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 书脊规格（不可变，外部只读）。
 *
 * @property spineGapMm 相邻书脊间距（mm），钳到 [0, 40]（判据①）。
 * @property tiltDeg 书脊倾斜角（度），钳到 [0, 30]（判据②）。
 */
data class SpineSpec(
    val spineGapMm: Float,
    val tiltDeg: Float,
)

/**
 * 书脊状态快照（不可变，外部只读）。
 *
 * @property spec 当前书脊规格；未设间距时间距恒 0、倾角 0（判据⑥ Empty 口径）。
 * @property recognizability 露脊识别率，钳到 [0,1]（判据③）。
 * @property hardToFind 识别率 < 0.3 判为难寻（判据④）。
 */
data class SpineState(
    val spec: SpineSpec,
    val recognizability: Float,
    val hardToFind: Boolean,
)

/** 事件封闭集合：书架侧发动作，书脊规则收口在 [ShelfspineHost]。 */
sealed interface ShelfspineEvent {

    /** 设脊面间距；越界钳到 [0,40]，连续同间距同倾角幂等（判据①⑤）。 */
    data class SetGap(val g: Float) : ShelfspineEvent

    /** 设倾斜角；越界钳到 [0,30]，连续同倾角同间距幂等（判据②⑤）。 */
    data class SetTilt(val t: Float) : ShelfspineEvent

    /** 复位到未设间距态；累计统计不清零。 */
    data object Reset : ShelfspineEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 难寻 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfspineMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 间距或倾角越界被钳回。 */
    CLAMPED,

    /** 识别率过低，难寻置位。 */
    HARDFIND,

    /** 连续同间距同倾角，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / hardToFind）/ Empty（未设间距）/ Failed。 */
enum class ShelfspineStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
