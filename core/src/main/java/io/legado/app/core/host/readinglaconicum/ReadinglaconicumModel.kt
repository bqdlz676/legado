package io.legado.app.core.host.readinglaconicum

/**
 * 阅读干蒸室（laconicum）纯数据模型。
 * 为什么这样做：把室温与热源数收口成不可变快照，书页干燥度与焦脆判定由
 * Host 归一后回填；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与
 * core/host 其他子包互不 import。
 */

/**
 * 干蒸室规格（不可变，外部只读）。
 *
 * @property chamberTempC 室温（℃），钳到 [20, 120]，越界计 clamped（判据①）。
 * @property heatSourceCount 热源数，钳到 [0, 6]，越界计 clamped（判据②）。
 */
data class LaconicumSpec(
    val chamberTempC: Int,
    val heatSourceCount: Int,
)

/**
 * 干蒸室状态快照（不可变，外部只读）。
 *
 * @property spec 当前室温与热源数；未设室温时为 Empty（判据⑥）。
 * @property dryness 书页干燥度 = min(1, (120-室温)/100×0.4 + 热源数/6×0.6)，钳到 [0,1]（判据③）。
 * @property brittle 是否焦脆；室温 > 85℃ 时为 true（判据④）。
 */
data class LaconicumState(
    val spec: LaconicumSpec,
    val dryness: Float,
    val brittle: Boolean,
)

/** 事件封闭集合：设室温 / 设热源数 / 复位；钳制、焦脆与幂等规则收口在 [ReadinglaconicumHost]。 */
sealed interface ReadinglaconicumEvent {

    /** 设室温（℃）；越界钳到 [20, 120]，计 clamped（判据①）。 */
    data class SetTemp(val t: Int) : ReadinglaconicumEvent

    /** 设热源数；越界钳到 [0, 6]，计 clamped（判据②）。 */
    data class SetSources(val n: Int) : ReadinglaconicumEvent

    /** 复位到未设室温态；累计统计不清零。 */
    data object Reset : ReadinglaconicumEvent
}

/** 本包内收口标记：常规接受 / 室温或热源数钳制 / 焦脆触发 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class ReadinglaconicumMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 室温或热源数越界被钳回。 */
    CLAMPED,

    /** 触发焦脆判定（室温 > 85℃）。 */
    BRITTLE,

    /** 连续相同 (chamberTempC, heatSourceCount)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 内部不变量破裂，状态机进 Failed（保留分支；本契约公开事件集不进入）。 */
    FAILED_INPUT,
}

/** 宿主四态：Ready / Degraded（有 clamped / brittle）/ Empty（未设室温）/ Failed。 */
enum class ReadinglaconicumStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
