package io.legado.app.core.host.inkcedar

/**
 * 墨柏纯数据模型（为什么这样做：把柏干扭势与墨积折算成苍古度与是否僵硬的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 墨柏规格（不可变，外部只读）。
 *
 * @property trunkTwist 柏干扭势，钳到 [1, 10]（判据①）。
 * @property inkAccumulation 墨积 [0, 1]，钳到 [0, 1]（判据②）。
 */
data class CedarSpec(
    val trunkTwist: Int,
    val inkAccumulation: Float,
)

/**
 * 墨柏状态快照（不可变，外部只读）。
 *
 * @property spec 当前墨柏规格；未设扭势时扭势恒 0、墨积恒 0（判据⑥ Empty 口径）。
 * @property antiquity 苍古度，钳到 [0, 1]（判据③）。
 * @property rigid 苍古度 < 0.25 判为僵硬（判据④）。
 */
data class CedarState(
    val spec: CedarSpec,
    val antiquity: Float,
    val rigid: Boolean,
)

/** 事件封闭集合：墨柏发动作，扭势 / 墨积规则收口在 [InkcedarHost]。 */
sealed interface InkcedarEvent {

    /** 设柏干扭势；越界钳到 [1, 10]，连续同扭势同墨积幂等（判据①⑤）。 */
    data class SetTwist(val n: Int) : InkcedarEvent

    /** 设墨积；越界钳到 [0, 1]，连续同墨积同扭势幂等（判据②⑤）。 */
    data class SetAccumulation(val a: Float) : InkcedarEvent

    /** 复位到未设扭势态；累计统计不清零。 */
    data object Reset : InkcedarEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 僵硬 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkcedarMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 扭势或墨积越界被钳回区间。 */
    CLAMPED,

    /** 苍古度 < 0.25，判为僵硬。 */
    RIGID,

    /** 连续同扭势同墨积，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / rigid）/ Empty（未设扭势）/ Failed。 */
enum class InkcedarStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
