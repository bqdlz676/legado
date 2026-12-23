package io.legado.app.core.host.inkburntumber

/**
 * 焦赭墨纯数据模型（为什么这样做：把煅烧温与铁氧含量折算成暖褐深度与是否发黑的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 焦赭墨规格（不可变，外部只读）。
 *
 * @property calcineTempC 煅烧温（℃），钳到 [120, 600]（判据①）。
 * @property ironOxideRatio 铁氧含量比，钳到 [0, 1]（判据②）。
 */
data class BurntumberSpec(
    val calcineTempC: Float,
    val ironOxideRatio: Float,
)

/**
 * 焦赭墨状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；未设煅温时恒温 0、铁氧 0（判据⑥ Empty 口径）。
 * @property warmth 暖褐深度归一值，钳到 [0, 1]（判据③）。
 * @property blackened 煅烧温严格大于 520℃ 时判为发黑（判据④）。
 */
data class BurntumberState(
    val spec: BurntumberSpec,
    val warmth: Float,
    val blackened: Boolean,
)

/** 事件封闭集合：焦赭墨发动作，煅烧规则收口在 [InkburntumberHost]。 */
sealed interface InkburntumberEvent {

    /** 设煅烧温；越界钳到 [120, 600]，连续同温同铁幂等（判据①⑤）。 */
    data class SetTemp(val t: Float) : InkburntumberEvent

    /** 设铁氧含量；越界钳到 [0, 1]，连续同铁同温幂等（判据②⑤）。 */
    data class SetIron(val r: Float) : InkburntumberEvent

    /** 复位到未设煅温态；累计统计不清零。 */
    data object Reset : InkburntumberEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 发黑 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkburntumberMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 煅温或铁氧比越界被钳回。 */
    CLAMPED,

    /** 煅温超限，墨色判发黑。 */
    BLACKENED,

    /** 连续同温同铁，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / blackened）/ Empty（未设煅温）/ Failed。 */
enum class InkburntumberStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
