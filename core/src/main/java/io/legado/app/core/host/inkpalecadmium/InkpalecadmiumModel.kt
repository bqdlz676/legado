package io.legado.app.core.host.inkpalecadmium

/**
 * 淡镉黄纯数据模型（为什么这样做：把镉黄比例与调白量折算成明黄柔和度与是否发粉的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 淡镉黄规格（不可变，外部只读）。
 *
 * @property cadmiumRatio 镉黄比例，钳到 [0, 1]（判据①）。
 * @property whitening 调白量，钳到 [0, 1]（判据②）。
 */
data class PalecadmiumSpec(
    val cadmiumRatio: Float,
    val whitening: Float,
)

/**
 * 淡镉黄状态快照（不可变，外部只读）。
 *
 * @property spec 当前淡镉黄规格；未设镉黄时比例恒 0、调白量 0（判据⑥ Empty 口径）。
 * @property softness 明黄柔和度，按判据③折算并钳到 [0, 1]。
 * @property pinkening 调白量 > 0.7 判为发粉（判据④）。
 */
data class PalecadmiumState(
    val spec: PalecadmiumSpec,
    val softness: Float,
    val pinkening: Boolean,
)

/** 事件封闭集合：淡镉黄发动作，镉黄比例 / 调白量规则收口在 [InkpalecadmiumHost]。 */
sealed interface InkpalecadmiumEvent {

    /** 设镉黄比例；越界钳到 [0, 1]，连续同比例同调白幂等（判据①⑤）。 */
    data class SetCadmium(val v: Float) : InkpalecadmiumEvent

    /** 设调白量；越界钳到 [0, 1]，连续同调白同比例幂等（判据②⑤）。 */
    data class SetWhite(val v: Float) : InkpalecadmiumEvent

    /** 复位到未设镉黄态；累计统计不清零。 */
    data object Reset : InkpalecadmiumEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 发粉 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkpalecadmiumMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 镉黄比例或调白量越界被钳回。 */
    CLAMPED,

    /** 调白量高于发粉阈值，判发粉。 */
    PINKENING,

    /** 连续同比例同调白，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / pinkening）/ Empty（未设镉黄）/ Failed。 */
enum class InkpalecadmiumStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
