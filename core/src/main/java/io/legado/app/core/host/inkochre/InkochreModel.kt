package io.legado.app.core.host.inkochre

/**
 * 赭石墨纯数据模型（为什么这样做：把含铁量与煅烧温度折算成暖调强度与是否发灰的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 赭石墨规格（不可变，外部只读）。
 *
 * @property ironRatio 含铁量比，钳到 [0, 1]（判据①）。
 * @property calcineTempC 煅烧温度（℃），钳到 [0, 900]（判据②）。
 */
data class OchreSpec(
    val ironRatio: Float,
    val calcineTempC: Int,
)

/**
 * 赭石墨状态快照（不可变，外部只读）。
 *
 * @property spec 当前赭石墨规格；未设含铁时含铁恒 0、温度 0（判据⑥ Empty 口径）。
 * @property warmth 暖调强度归一值，钳到 [0, 1]（判据③）。
 * @property dulled 煅烧温度严格大于 700 时判为发灰（判据④）。
 */
data class OchreState(
    val spec: OchreSpec,
    val warmth: Float,
    val dulled: Boolean,
)

/** 事件封闭集合：赭石墨发动作，暖调规则收口在 [InkochreHost]。 */
sealed interface InkochreEvent {

    /** 设含铁量比；越界钳到 [0, 1]，连续同含铁同温度幂等（判据①⑤）。 */
    data class SetIron(val v: Float) : InkochreEvent

    /** 设煅烧温度；越界钳到 [0, 900]，连续同温度同含铁幂等（判据②⑤）。 */
    data class SetTemp(val t: Int) : InkochreEvent

    /** 复位到未设含铁态；累计统计不清零。 */
    data object Reset : InkochreEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 发灰 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkochreMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 含铁量比或煅烧温度越界被钳回。 */
    CLAMPED,

    /** 温度超限，赭石墨判发灰。 */
    DULLED,

    /** 连续同含铁同温度，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / dulled）/ Empty（未设含铁）/ Failed。 */
enum class InkochreStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
