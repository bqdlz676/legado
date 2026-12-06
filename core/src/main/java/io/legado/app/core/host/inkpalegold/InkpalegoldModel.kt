package io.legado.app.core.host.inkpalegold

/**
 * 淡金（pale gold）纯数据模型（为什么这样做：把金粉浓度与胶稠度归一后的淡金光泽、
 * 泛灰判定收口成不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 淡金规格（不可变，外部只读）。
 *
 * @property goldRatio 金粉浓度，钳到 [0, 1]（判据①）。
 * @property glueViscosity 胶稠度，钳到 [0, 1]（判据②）。
 */
data class PalegoldSpec(
    val goldRatio: Float,
    val glueViscosity: Float,
)

/**
 * 淡金状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；未设金粉时金粉取下限、胶稠度取下限（判据⑥ Empty）。
 * @property luster 淡金光泽归一值，钳到 [0, 1]（判据③）。
 * @property greyed 是否泛灰；胶稠度 > 0.8 为 true（判据④）。
 */
data class PalegoldState(
    val spec: PalegoldSpec,
    val luster: Float,
    val greyed: Boolean,
)

/** 事件封闭集合：排版侧发动作，淡金规则收口在 [InkpalegoldHost]。 */
sealed interface InkpalegoldEvent {

    /** 设金粉浓度；越界钳到 [0, 1]，同金粉同胶稠度幂等（判据①⑤）。 */
    data class SetGold(val v: Float) : InkpalegoldEvent

    /** 设胶稠度；越界钳到 [0, 1]，同金粉同胶稠度幂等（判据②⑤）。 */
    data class SetGlue(val v: Float) : InkpalegoldEvent

    /** 复位到无金粉态；累计统计不清零。 */
    data object Reset : InkpalegoldEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 泛灰 / 同参幂等 / 拒入 / 非法输入进 Failed。 */
enum class InkpalegoldMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 金粉或胶稠度越界被钳回。 */
    CLAMPED,

    /** 胶稠度高于泛灰闸门。 */
    GREYED,

    /** 连续同金粉同胶稠度，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非法输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / greyed）/ Empty（未设金粉）/ Failed。 */
enum class InkpalegoldStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
