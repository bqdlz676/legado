package io.legado.app.core.host.inkpine

/**
 * 墨松纯数据模型（为什么这样做：把枝层数与墨枯度收口成不可变快照，苍劲度折算与
 * 僵硬判定由 Host 归一后回填；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与
 * core/host 其他子包互不 import）。
 */

/**
 * 墨松规格（不可变，外部只读）。
 *
 * @property branchLayers 枝层数，钳到 [2,9]，越界计 clamped（判据①）。
 * @property inkDryness 墨枯度，钳到 [0,1]，越界计 clamped（判据②）。
 */
data class PineSpec(
    val branchLayers: Int,
    val inkDryness: Float,
)

/**
 * 墨松状态快照（不可变，外部只读）。
 *
 * @property spec 当前枝层数与墨枯度；未设枝层时为 Empty（判据⑥）。
 * @property vigor 苍劲度 = min(1, 枝层数/9 × 0.5 + 墨枯度 × 0.5)，钳到 [0,1]（判据③）。
 * @property rigid 是否僵硬；vigor < 0.3 时为 true（判据④）。
 */
data class PineState(
    val spec: PineSpec,
    val vigor: Float,
    val rigid: Boolean,
)

/** 事件封闭集合：设枝层数 / 设墨枯度 / 复位；钳制、僵硬与幂等规则收口在 [InkpineHost]。 */
sealed interface InkpineEvent {

    /** 设枝层数；越界钳到 [2,9]，计 clamped（判据①）。 */
    data class SetLayers(val n: Int) : InkpineEvent

    /** 设墨枯度；越界钳到 [0,1]，计 clamped（判据②）。 */
    data class SetDryness(val d: Float) : InkpineEvent

    /** 复位到未设枝层态；累计统计不清零。 */
    data object Reset : InkpineEvent
}

/** 本包内收口标记：常规接受 / 枝层或枯度钳制 / 僵硬触发 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class InkpineMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 枝层数或墨枯度越界被钳回。 */
    CLAMPED,

    /** 触发僵硬判定（vigor < 0.3）。 */
    RIGID,

    /** 连续相同 (branchLayers, inkDryness)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 输入含非有限浮点，状态机进 Failed。 */
    FAILED_INPUT,
}

/** 宿主四态：Ready / Degraded（有 clamped / rigid）/ Empty（未设枝层）/ Failed。 */
enum class InkpineStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
