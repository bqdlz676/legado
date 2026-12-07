package io.legado.app.core.host.wmarkblank

/**
 * 水印空态判定纯数据模型（纯 JVM 纯数据，不做渲染、不碰文案框架；本包与其他 host 子包互不 import）。
 *
 * 收口口径：三种空态——画布过小、间距为 0、透明度为 0；每种空态收口为稳定文案键 copyKey
 * 与建议键 suggestion，由视觉侧做多语映射。全部运算只用整数，不持有平台类型。
 */

/**
 * 空态文案（不可变，外部只读）。
 *
 * @property copyKey 文案键；Ready 常规态为空串。
 * @property suggestion 建议键；Ready 常规态为空串。
 */
data class BlankPresentation(
    val copyKey: String,
    val suggestion: String,
)

/**
 * 空态判定快照（不可变，外部只读）。
 *
 * @property canvasW 画布宽。
 * @property canvasH 画布高。
 * @property tileW 单枚水印宽。
 * @property gapX 横向间距。
 * @property gapY 纵向间距。
 * @property alpha 透明度千分比。
 * @property presentation 当前文案与建议键。
 * @property lastEventMs 最近一次事件的时间戳，由壳层下发，Host 不取系统时钟。
 */
data class BlankState(
    val canvasW: Int,
    val canvasH: Int,
    val tileW: Int,
    val gapX: Int,
    val gapY: Int,
    val alpha: Int,
    val presentation: BlankPresentation,
    val lastEventMs: Long,
)

/** 事件封闭集合：壳层发动作，空态规则收口在 [WmarkblankHost]。 */
sealed interface WmarkblankEvent {

    /** 检查就绪：下发布布参数；nowMs 由壳层传入，Host 不取系统时钟。 */
    data class Inspect(
        val canvasW: Int,
        val canvasH: Int,
        val tileW: Int,
        val gapX: Int,
        val gapY: Int,
        val alpha: Int,
        val nowMs: Long,
    ) : WmarkblankEvent

    /** 复位到未检查态；累计统计不清零。 */
    data object Reset : WmarkblankEvent
}

/** 本包内收口标记：常规 / 画布过小 / 间距为零 / 透明度为零 / 拒入 / 非法 / 同参幂等。 */
enum class WmarkblankMark {

    /** 常规可展示。 */
    PLAIN,

    /** 画布装不下一枚水印。 */
    TOO_SMALL,

    /** 横向或纵向间距为 0。 */
    GAP_ZERO,

    /** 透明度为 0。 */
    ALPHA_ZERO,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 入参不可解释，进 Failed。 */
    INVALID,

    /** 连续同参未改状态。 */
    IDEMPOTENT,
}

/** 宿主四态：Ready / Degraded / Empty（三种空态）/ Failed（reason 空串表正常，无 null 兜底）。 */
sealed interface WmarkblankStage {

    data object Ready : WmarkblankStage

    data object Degraded : WmarkblankStage

    data object Empty : WmarkblankStage

    data object Failed : WmarkblankStage
}
