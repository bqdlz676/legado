package io.legado.app.core.host.inksapgreen2

/**
 * 汁绿（sap green）纯数据模型。
 * 为什么这样做：把叶汁份与明矾量收口成不可变快照，鲜绿通透与发黄判定由
 * Host 归一后回填；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与
 * core/host 其他子包互不 import。
 */

/**
 * 汁绿规格（不可变，外部只读）。
 *
 * @property juiceParts 叶汁份（份），钳到 [0, 18]，越界计 clamped（判据①）。
 * @property alumRatio 明矾占比，钳到 [0, 1]，越界计 clamped（判据②）。
 */
data class Inksapgreen2Spec(
    val juiceParts: Int,
    val alumRatio: Float,
)

/**
 * 汁绿状态快照（不可变，外部只读）。
 *
 * @property spec 当前叶汁份与明矾占比；未设叶汁时为 Empty（判据⑥）。
 * @property freshness 鲜绿通透 = min(1, 叶汁/18×0.65 + (1-明矾)×0.35)，钳到 [0,1]（判据③）。
 * @property yellowing 是否发黄；明矾占比 > 0.6 时为 true（判据④）。
 */
data class Inksapgreen2State(
    val spec: Inksapgreen2Spec,
    val freshness: Float,
    val yellowing: Boolean,
)

/** 事件封闭集合：设叶汁 / 设明矾 / 复位；钳制、发黄与幂等规则收口在 [Inksapgreen2Host]。 */
sealed interface Inksapgreen2Event {

    /** 设叶汁份；越界钳到 [0, 18]，计 clamped（判据①）。 */
    data class SetJuice(val n: Int) : Inksapgreen2Event

    /** 设明矾占比；越界钳到 [0, 1]，计 clamped（判据②）。 */
    data class SetAlum(val v: Float) : Inksapgreen2Event

    /** 复位到未设叶汁态；累计统计不清零。 */
    data object Reset : Inksapgreen2Event
}

/** 本包内收口标记：常规接受 / 叶汁或明矾钳制 / 发黄触发 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class Inksapgreen2Mark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 叶汁或明矾越界被钳回。 */
    CLAMPED,

    /** 触发发黄判定（明矾占比 > 0.6）。 */
    YELLOWING,

    /** 连续相同 (juiceParts, alumRatio)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 输入含非有限浮点，状态机进 Failed。 */
    FAILED_INPUT,
}

/** 宿主四态：Ready / Degraded（有 clamped / yellowing）/ Empty（未设叶汁）/ Failed。 */
enum class Inksapgreen2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
