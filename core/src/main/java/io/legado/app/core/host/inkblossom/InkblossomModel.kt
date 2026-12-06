package io.legado.app.core.host.inkblossom

/**
 * 墨花纯数据模型（为什么这样做：把花瓣数与墨晕折算成绽势与是否漶漫的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 墨花规格（不可变，外部只读）。
 *
 * @property petalCount 花瓣数，钳到 [3, 20]（判据①）。
 * @property inkBleed 墨晕程度，钳到 [0, 1]（判据②）。
 */
data class BlossomSpec(
    val petalCount: Int,
    val inkBleed: Float,
)

/**
 * 墨花状态快照（不可变，外部只读）。
 *
 * @property spec 当前墨花规格；未设花瓣时花瓣数 3、墨晕 0（判据⑥ Empty 口径）。
 * @property bloom 绽势，钳到 [0, 1]（判据③）。
 * @property smeared 墨晕超过 0.85 判为漶漫（判据④）。
 */
data class BlossomState(
    val spec: BlossomSpec,
    val bloom: Float,
    val smeared: Boolean,
)

/** 事件封闭集合：墨花侧发动作，绽势规则收口在 [InkblossomHost]。 */
sealed interface InkblossomEvent {

    /** 上报花瓣数；越界钳到 [3, 20]，连续同瓣数同墨晕幂等（判据①⑤）。 */
    data class SetPetals(val n: Int) : InkblossomEvent

    /** 上报墨晕；越界钳到 [0, 1]，连续同墨晕同瓣数幂等（判据②⑤）。 */
    data class SetBleed(val b: Float) : InkblossomEvent

    /** 复位到未设花瓣态；累计统计不清零。 */
    data object Reset : InkblossomEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 漶漫 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkblossomMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 花瓣数或墨晕越界被钳回。 */
    CLAMPED,

    /** 墨晕过重，漶漫置位。 */
    SMEARED,

    /** 连续同瓣数同墨晕，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / smeared）/ Empty（未设花瓣）/ Failed。 */
enum class InkblossomStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
