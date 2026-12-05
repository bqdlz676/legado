package io.legado.app.core.host.readingpavilion

/**
 * 阅读亭纯数据模型（为什么这样做：把亭顶跨度与立柱数折算成遮蔽率与是否漏风的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 阅读亭规格（不可变，外部只读）。
 *
 * @property spanDp 亭顶跨度（dp），钳到 [300, 1200]（判据①）。
 * @property pillarCount 立柱数，钳到 [1, 12]（判据②）。
 */
data class PavilionSpec(
    val spanDp: Float,
    val pillarCount: Int,
)

/**
 * 阅读亭状态快照（不可变，外部只读）。
 *
 * @property spec 当前阅读亭规格；未设跨度时跨度恒 0、立柱数 1（判据⑥ Empty 口径）。
 * @property coverRatio 遮蔽率，钳到 [0, 1]（判据③）。
 * @property leaky 遮蔽率 < 0.25 判为漏风（判据④）。
 */
data class PavilionState(
    val spec: PavilionSpec,
    val coverRatio: Float,
    val leaky: Boolean,
)

/** 事件封闭集合：阅读亭发动作，跨度 / 立柱数规则收口在 [ReadingpavilionHost]。 */
sealed interface ReadingpavilionEvent {

    /** 设跨度；越界钳到 [300, 1200]，连续同跨度同立柱数幂等（判据①⑤）。 */
    data class SetSpan(val d: Float) : ReadingpavilionEvent

    /** 设立柱数；越界钳到 [1, 12]，连续同立柱数同跨度幂等（判据②⑤）。 */
    data class SetPillars(val n: Int) : ReadingpavilionEvent

    /** 复位到未设跨度态；累计统计不清零。 */
    data object Reset : ReadingpavilionEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 亭漏风 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingpavilionMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 跨度或立柱数越界被钳回。 */
    CLAMPED,

    /** 遮蔽率低于阈值，亭体漏风。 */
    LEAKY,

    /** 连续同跨度同立柱数，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / leaky）/ Empty（未设跨度）/ Failed。 */
enum class ReadingpavilionStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
