package io.legado.app.core.host.readingcortile

/**
 * 阅读内院纯数据模型（为什么这样做：把院心露天比与回廊深折算成院读适宜度与是否阴湿的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 内院规格（不可变，外部只读）。
 *
 * @property openSkyRatio 院心露天比，钳到 [0, 1]（判据①）。
 * @property arcadeDepthDp 回廊深（dp），钳到 [200, 1200]（判据②）。
 */
data class CortileSpec(
    val openSkyRatio: Float,
    val arcadeDepthDp: Float,
)

/**
 * 内院状态快照（不可变，外部只读）。
 *
 * @property spec 当前内院规格；未设露天比时露天比恒 0、回廊深恒 200（判据⑥ Empty 口径）。
 * @property suitability 院读适宜度，按判据③折算并钳到 [0, 1]。
 * @property damp 露天比 < 0.15 判为阴湿（判据④）。
 */
data class CortileState(
    val spec: CortileSpec,
    val suitability: Float,
    val damp: Boolean,
)

/** 事件封闭集合：阅读内院发动作，露天比 / 回廊深规则收口在 [ReadingcortileHost]。 */
sealed interface ReadingcortileEvent {

    /** 设院心露天比；越界钳到 [0, 1]，连续同比同深幂等（判据①⑤）。 */
    data class SetSky(val r: Float) : ReadingcortileEvent

    /** 设回廊深（dp）；越界钳到 [200, 1200]，连续同深同比幂等（判据②⑤）。 */
    data class SetArcade(val d: Float) : ReadingcortileEvent

    /** 复位到未设露天比态；累计统计不清零。 */
    data object Reset : ReadingcortileEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 阴湿 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingcortileMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 露天比或回廊深越界被钳回区间。 */
    CLAMPED,

    /** 露天比 < 0.15，判为阴湿。 */
    DAMP,

    /** 连续同比同深，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / damp）/ Empty（未设露天比）/ Failed。 */
enum class ReadingcortileStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
