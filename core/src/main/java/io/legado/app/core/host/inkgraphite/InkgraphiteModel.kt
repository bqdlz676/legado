package io.legado.app.core.host.inkgraphite

/**
 * 石墨墨纯数据模型（为什么这样做：把石墨鳞片径与碾压力归一后的银灰光泽、剥层判定收口成
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 石墨墨规格（不可变，外部只读）。
 *
 * @property flakeMicron 鳞片径（微米），钳到 [1, 80]（判据①）。
 * @property crushForceN 碾压力（牛），钳到 [0, 300]（判据②）。
 */
data class GraphiteSpec(
    val flakeMicron: Float,
    val crushForceN: Float,
)

/**
 * 石墨墨状态快照（不可变，外部只读）。
 *
 * @property spec 当前石墨墨规格；未设鳞径时鳞径取下限、压力取下限（判据⑥ Empty）。
 * @property sheen 银灰光泽归一值，钳到 [0, 1]（判据③）。
 * @property flaked 是否已剥层；钳制后压力 > 240 为 true（判据④）。
 */
data class GraphiteState(
    val spec: GraphiteSpec,
    val sheen: Float,
    val flaked: Boolean,
)

/** 事件封闭集合：排版侧发动作，石墨墨规则收口在 [InkgraphiteHost]。 */
sealed interface InkgraphiteEvent {

    /** 设鳞片径；越界钳到 [1, 80]，同径同压幂等（判据①⑤）。 */
    data class SetFlake(val f: Float) : InkgraphiteEvent

    /** 设碾压力；越界钳到 [0, 300]，同径同压幂等（判据②⑤）。 */
    data class SetCrush(val c: Float) : InkgraphiteEvent

    /** 复位到无鳞径态；累计统计不清零。 */
    data object Reset : InkgraphiteEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 剥层 / 同参幂等 / 拒入 / 非有限输入进 Failed。 */
enum class InkgraphiteMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 鳞径或压力越界被钳回。 */
    CLAMPED,

    /** 压力高于阈值，鳞片剥层。 */
    FLAKED,

    /** 连续同径同压，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / flaked）/ Empty（未设鳞径）/ Failed。 */
enum class InkgraphiteStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
