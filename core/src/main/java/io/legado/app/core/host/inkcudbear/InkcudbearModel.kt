package io.legado.app.core.host.inkcudbear

/**
 * 紫胶墨（cudbear）纯数据模型。
 * 为什么这样做：把地衣浸取浓度与碱液比例收口成不可变快照，紫调饱和与发灰判定由
 * Host 归一后回填；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与
 * core/host 其他子包互不 import。
 */

/**
 * 紫胶墨规格（不可变，外部只读）。
 *
 * @property extractRatio 地衣浸取浓度比，钳到 [0, 1]，越界计 clamped（判据①）。
 * @property alkaliRatio 碱液比例，钳到 [0, 0.4]，越界计 clamped（判据②）。
 */
data class CudbearSpec(
    val extractRatio: Float,
    val alkaliRatio: Float,
)

/**
 * 紫胶墨状态快照（不可变，外部只读）。
 *
 * @property spec 当前浸取浓度与碱液比例；未设浸取时为 Empty（判据⑥）。
 * @property saturation 紫调饱和度 = min(1, 浸取×0.7 + 碱液/0.4×0.3)，钳到 [0,1]（判据③）。
 * @property greyed 是否发灰；碱液比例 > 0.3 时为 true（判据④）。
 */
data class CudbearState(
    val spec: CudbearSpec,
    val saturation: Float,
    val greyed: Boolean,
)

/** 事件封闭集合：设浸取浓度 / 设碱液比例 / 复位；钳制、发灰与幂等规则收口在 [InkcudbearHost]。 */
sealed interface InkcudbearEvent {

    /** 设地衣浸取浓度比；越界钳到 [0, 1]，计 clamped（判据①）。 */
    data class SetExtract(val v: Float) : InkcudbearEvent

    /** 设碱液比例；越界钳到 [0, 0.4]，计 clamped（判据②）。 */
    data class SetAlkali(val v: Float) : InkcudbearEvent

    /** 复位到未设浸取态；累计统计不清零。 */
    data object Reset : InkcudbearEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 发灰触发 / 同参幂等 / 空态拒入 / 非法输入进 Failed。 */
enum class InkcudbearMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 浸取浓度或碱液比例越界被钳回区间。 */
    CLAMPED,

    /** 碱液比例 > 0.3，判为发灰。 */
    GREYED,

    /** 连续相同 (浸取, 碱液)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 输入含非有限浮点，状态机进 Failed。 */
    FAILED_INPUT,
}

/** 宿主四态：Ready / Degraded（有 clamped / greyed）/ Empty（未设浸取）/ Failed。 */
enum class InkcudbearStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
