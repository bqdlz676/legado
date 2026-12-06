package io.legado.app.core.host.readinghorreum

/**
 * 阅读谷仓纯数据模型（为什么这样做：把囤间数与气窗数折算成干爽存书量与是否霉变的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 谷仓规格（不可变，外部只读）。
 *
 * @property bayCount 囤间数，钳到 [1, 12]（判据①）。
 * @property ventCount 气窗数，钳到 [0, 16]（判据②）。
 */
data class HorreumSpec(
    val bayCount: Int,
    val ventCount: Int,
)

/**
 * 谷仓状态快照（不可变，外部只读）。
 *
 * @property spec 当前谷仓规格；未设囤间时两数恒 0（判据⑥ Empty 口径）。
 * @property dryness 干爽存书归一值，钳到 [0, 1]（判据③）。
 * @property mouldy 气窗数严格小于 3 时判为霉变（判据④）。
 */
data class HorreumState(
    val spec: HorreumSpec,
    val dryness: Float,
    val mouldy: Boolean,
)

/** 事件封闭集合：阅读谷仓发动作，干爽与霉变规则收口在 [ReadinghorreumHost]。 */
sealed interface ReadinghorreumEvent {

    /** 设囤间数；越界钳到 [1, 12]，连续同囤间同气窗幂等（判据①⑤）。 */
    data class SetBays(val n: Int) : ReadinghorreumEvent

    /** 设气窗数；越界钳到 [0, 16]，连续同气窗同囤间幂等（判据②⑤）。 */
    data class SetVents(val v: Int) : ReadinghorreumEvent

    /** 复位到未设囤间态；累计统计不清零。 */
    data object Reset : ReadinghorreumEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 霉变 / 同参幂等 / 空态拒入 / 非法输入进 Failed。 */
enum class ReadinghorreumMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 囤间或气窗越界被钳回。 */
    CLAMPED,

    /** 气窗不足，谷仓判霉变。 */
    MOULDY,

    /** 连续同囤间同气窗，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非法输入进 Failed（本包入参均为 Int，保留口径以对齐三包契约）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / mouldy）/ Empty（未设囤间）/ Failed。 */
enum class ReadinghorreumStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
