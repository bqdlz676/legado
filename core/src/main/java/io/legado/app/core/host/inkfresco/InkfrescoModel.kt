package io.legado.app.core.host.inkfresco

/**
 * 墨壁画纯数据模型（为什么这样做：把画面数与颜料厚度归一后的层次感、
 * 剥落判定收口成不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，
 * 本包与其他 host 子包互不 import）。
 */

/**
 * 壁画规格（不可变，外部只读）。
 *
 * @property panelCount 画面数，钳到 [1, 12]（判据①）。
 * @property pigmentDepthMm 颜料厚度（毫米），钳到 [0.1, 3.0]（判据②）。
 */
data class FrescoSpec(
    val panelCount: Int,
    val pigmentDepthMm: Float,
)

/**
 * 壁画状态快照（不可变，外部只读）。
 *
 * @property spec 当前壁画规格；未设画面数时块数取下限、厚度取下限（判据⑥ Empty）。
 * @property layering 层次感归一值，钳到 [0, 1]（判据③）。
 * @property peeling 是否剥落；颜料厚度 < 0.5 为 true（判据④）。
 */
data class FrescoState(
    val spec: FrescoSpec,
    val layering: Float,
    val peeling: Boolean,
)

/** 事件封闭集合：排版侧发动作，壁画规则收口在 [InkfrescoHost]。 */
sealed interface InkfrescoEvent {

    /** 设画面数；越界钳到 [1, 12]，同块同厚幂等（判据①⑤）。 */
    data class SetPanels(val n: Int) : InkfrescoEvent

    /** 设颜料厚度；越界钳到 [0.1, 3.0]，同块同厚幂等（判据②⑤）。 */
    data class SetPigment(val d: Float) : InkfrescoEvent

    /** 复位到无画面数态；累计统计不清零。 */
    data object Reset : InkfrescoEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 剥落 / 同参幂等 / 拒入 / 非有限输入进 Failed。 */
enum class FrescoMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 画面数或颜料厚度越界被钳回。 */
    CLAMPED,

    /** 颜料厚度低于阈值，壁画剥落。 */
    PEELING,

    /** 连续同块同厚，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / peeling）/ Empty（未设画面数）/ Failed。 */
enum class FrescoStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
