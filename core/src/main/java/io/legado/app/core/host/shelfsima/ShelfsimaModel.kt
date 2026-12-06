package io.legado.app.core.host.shelfsima

/**
 * 反曲线脚（sima）纯数据模型。
 * 为什么这样做：把上凹弧深与过渡厚度收口成不可变快照，冠部收束与崩边判定由
 * Host 归一后回填；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与
 * core/host 其他子包互不 import。
 */

/**
 * 角线规格（不可变，外部只读）。
 *
 * @property concaveDepthMm 上凹弧深（mm），钳到 [3, 45]，越界计 clamped（判据①）。
 * @property transitionMm 过渡厚度（mm），钳到 [2, 30]，越界计 clamped（判据②）。
 */
data class SimaSpec(
    val concaveDepthMm: Float,
    val transitionMm: Float,
)

/**
 * 角线状态快照（不可变，外部只读）。
 *
 * @property spec 当前弧深与过渡厚度；未设弧深时为 Empty（判据⑥）。
 * @property crowning 冠部收束度 = min(1, 弧深/45×0.6 + 过渡/30×0.4)，钳到 [0,1]（判据③）。
 * @property chipped 是否崩边；弧深 > 过渡厚度×3 时为 true（判据④）。
 */
data class SimaState(
    val spec: SimaSpec,
    val crowning: Float,
    val chipped: Boolean,
)

/** 事件封闭集合：设弧深 / 设过渡厚度 / 复位；钳制、崩边与幂等规则收口在 [ShelfsimaHost]。 */
sealed interface ShelfsimaEvent {

    /** 设上凹弧深（mm）；越界钳到 [3, 45]，计 clamped（判据①）。 */
    data class SetDepth(val v: Float) : ShelfsimaEvent

    /** 设过渡厚度（mm）；越界钳到 [2, 30]，计 clamped（判据②）。 */
    data class SetTransition(val v: Float) : ShelfsimaEvent

    /** 复位到未设弧深态；累计统计不清零。 */
    data object Reset : ShelfsimaEvent
}

/** 本包内收口标记：常规接受 / 弧深或厚度钳制 / 崩边触发 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class ShelfsimaMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 弧深或过渡厚度越界被钳回。 */
    CLAMPED,

    /** 触发崩边判定（弧深 > 过渡厚度×3）。 */
    CHIPPED,

    /** 连续相同 (concaveDepthMm, transitionMm)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 输入含非有限浮点，状态机进 Failed。 */
    FAILED_INPUT,
}

/** 宿主四态：Ready / Degraded（有 clamped / chipped）/ Empty（未设弧深）/ Failed。 */
enum class ShelfsimaStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
