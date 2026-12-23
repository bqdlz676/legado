package io.legado.app.core.host.readingpinacotheca

/**
 * 阅读图画陈列廊纯数据模型（为什么这样做：把画框数与顶灯排数折算成观览动线顺畅度与是否眩光的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有展厅 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 陈列廊规格（不可变，外部只读）。
 *
 * @property frameCount 画框数，钳到 [4, 120]（判据①）。
 * @property trackLightRows 顶灯排数，钳到 [1, 8]（判据②）。
 */
data class PinacothecaSpec(
    val frameCount: Int,
    val trackLightRows: Int,
)

/**
 * 陈列廊状态快照（不可变，外部只读）。
 *
 * @property spec 当前陈列廊规格；未设画框时画框数恒 4、顶灯排数恒 1（判据⑥ Empty 口径）。
 * @property circulation 观览动线顺畅度归一值，按判据③折算并钳到 [0, 1]。
 * @property glaring 顶灯排数严格大于 6 排时判为眩光（判据④）。
 */
data class PinacothecaState(
    val spec: PinacothecaSpec,
    val circulation: Float,
    val glaring: Boolean,
)

/** 事件封闭集合：观览侧发动作，画框数 / 顶灯排数规则收口在 [ReadingpinacothecaHost]。 */
sealed interface ReadingpinacothecaEvent {

    /** 设画框数；越界钳到 [4, 120]，连续同框同灯幂等（判据①⑤）。 */
    data class SetFrames(val n: Int) : ReadingpinacothecaEvent

    /** 设顶灯排数；越界钳到 [1, 8]，连续同灯同框幂等（判据②⑤）。 */
    data class SetLights(val r: Int) : ReadingpinacothecaEvent

    /** 复位到未设画框态；累计统计不清零。 */
    data object Reset : ReadingpinacothecaEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 眩光 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingpinacothecaMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 画框数或顶灯排数越界被钳回区间。 */
    CLAMPED,

    /** 顶灯排数 > 6，判为眩光。 */
    GLARING,

    /** 连续同框同灯，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限输入进 Failed（本包输入恒为 Int，预留收口）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / glaring）/ Empty（未设画框）/ Failed。 */
enum class ReadingpinacothecaStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
