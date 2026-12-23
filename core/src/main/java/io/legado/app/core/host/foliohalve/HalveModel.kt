package io.legado.app.core.host.foliohalve

/**
 * 对开折页 · 全张分折几何模型（纯 JVM 整数；为什么这样做：把全张宽、折数与每折宽度收口成
 * 不可变整数快照，余数是否为零与建议折数同包内推导；适用条件：不持画布、不取系统钟、
 * 本包与其他 host 子包互不 import，nowMs 一律由接线侧入参）。
 */

/**
 * 分折结果快照（不可变，外部只读）。
 *
 * @property fullW 全张宽 px；@property folds 生效折数（夹紧后）。
 * @property foldW 每折宽度 px（整数除法）；@property remainder 除后余数。
 * @property stillIntegral 折后是否仍整（余数 0 即整折）。
 * @property suggestedFolds 在全张宽下可整除且不超过生效折数的最大折数；无候选时为 1。
 */
data class HalveResult(
    val fullW: Int,
    val folds: Int,
    val foldW: Int,
    val remainder: Int,
    val stillIntegral: Boolean,
    val suggestedFolds: Int,
)

/** 事件封闭集合：携入全张宽与折数 / 复位；nowMs 为接线侧时间戳，仅打点不参与几何判定。 */
sealed interface HalveEvent {

    /** 携入全张宽 fullW 与折数 folds；nowMs 仅作最近观测打点。 */
    data class SetSheet(val fullW: Int, val folds: Int, val nowMs: Long) : HalveEvent

    /** 复位到无规格态；累计统计不清零。 */
    data object Reset : HalveEvent
}

/** 本包内收口标记：常规 / 折数超宽夹紧 / 空态拒入 / 非法输入 / 幂等 / 复位。 */
enum class HalveMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 折数超出全张宽被夹紧到每折至少 1px。 */
    CLAMPED,

    /** 全张宽或折数为 0，落空态。 */
    EMPTY,

    /** Failed 或空态下被挡回的动作。 */
    REJECTED,

    /** 连续相同规格，状态未改。 */
    IDEMPOTENT,

    /** 非法整数输入进 Failed。 */
    INVALID,

    /** 复位事件。 */
    RESET,
}

/** 宿主四态：Ready / Degraded（夹紧降级）/ Empty（规格为零）/ Failed（非法输入）。 */
enum class HalveStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
