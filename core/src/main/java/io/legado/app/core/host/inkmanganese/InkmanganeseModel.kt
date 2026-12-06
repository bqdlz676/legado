package io.legado.app.core.host.inkmanganese

/**
 * 锰黑纯数据模型（为什么这样做：把锰矿比例与焙烧温阶折算成冷黑浓度与是否结块的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 锰黑规格（不可变，外部只读）。
 *
 * @property oreRatio 锰矿比例，钳到 [0, 1]（判据①）。
 * @property bakeStep 焙烧温阶，钳到 [0, 9]（判据②）。
 */
data class ManganeseSpec(
    val oreRatio: Float,
    val bakeStep: Int,
)

/**
 * 锰黑状态快照（不可变，外部只读）。
 *
 * @property spec 当前锰黑规格；未设锰矿比例时恒 0f / 0（判据⑥ Empty 口径）。
 * @property coolBlack 冷黑浓度归一值，钳到 [0, 1]（判据③）。
 * @property caked 焙烧温阶大于等于 8 时判结块（判据④）。
 */
data class ManganeseState(
    val spec: ManganeseSpec,
    val coolBlack: Float,
    val caked: Boolean,
)

/** 事件封闭集合：锰黑动作，冷黑浓度与结块规则收口在 [InkmanganeseHost]。 */
sealed interface InkmanganeseEvent {

    /** 设锰矿比例；越界钳到 [0, 1]，连续同矿同阶幂等（判据①⑤）。 */
    data class SetOre(val v: Float) : InkmanganeseEvent

    /** 设焙烧温阶；越界钳到 [0, 9]，连续同阶同矿幂等（判据②⑤）。 */
    data class SetBake(val n: Int) : InkmanganeseEvent

    /** 复位到未设锰矿比例态；累计统计不清零。 */
    data object Reset : InkmanganeseEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 结块 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkmanganeseMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 锰矿比例或焙烧温阶越界被钳回。 */
    CLAMPED,

    /** 焙烧温阶落结块闸门以内，判结块。 */
    CAKED,

    /** 连续同矿同阶，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / caked）/ Empty（未设锰矿比例）/ Failed。 */
enum class InkmanganeseStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
