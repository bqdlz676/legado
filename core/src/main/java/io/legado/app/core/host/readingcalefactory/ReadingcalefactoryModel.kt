package io.legado.app.core.host.readingcalefactory

/**
 * 取暖室纯数据模型（为什么这样做：把炉口数与室温折算成研读舒适度与是否燥热的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 取暖室规格（不可变，外部只读）。
 *
 * @property hearthCount 炉口数，钳到 [0, 6]（判据①）。
 * @property roomTempC 室温（摄氏度），钳到 [5, 40]（判据②）。
 */
data class CalefactorySpec(
    val hearthCount: Int,
    val roomTempC: Int,
)

/**
 * 取暖室状态快照（不可变，外部只读）。
 *
 * @property spec 当前取暖室规格；未设炉口时炉口恒 0、室温恒 5（判据⑥ Empty 口径）。
 * @property comfort 研读舒适归一值，钳到 [0, 1]（判据③）。
 * @property stuffy 室温严格大于 32 摄氏度时判燥热（判据④）。
 */
data class CalefactoryState(
    val spec: CalefactorySpec,
    val comfort: Float,
    val stuffy: Boolean,
)

/** 事件封闭集合：取暖室发动作，舒适与燥热规则收口在 [ReadingcalefactoryHost]。 */
sealed interface ReadingcalefactoryEvent {

    /** 设炉口数；越界钳到 [0, 6]，连续同口同温幂等（判据①⑤）。 */
    data class SetHearths(val n: Int) : ReadingcalefactoryEvent

    /** 设室温；越界钳到 [5, 40]，连续同温同口幂等（判据②⑤）。 */
    data class SetTemp(val n: Int) : ReadingcalefactoryEvent

    /** 复位到未设炉口态；累计统计不清零。 */
    data object Reset : ReadingcalefactoryEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 燥热 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingcalefactoryMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 炉口数或室温越界被钳回。 */
    CLAMPED,

    /** 室温落燥热闸门以内，室判燥热。 */
    STUFFY,

    /** 连续同口同温，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限输入进 Failed（本包预留收口，当前公共事件不可达）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / stuffy）/ Empty（未设炉口）/ Failed。 */
enum class ReadingcalefactoryStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
