package io.legado.app.core.host.earblank

/**
 * 书耳空态模型（为什么这样做：把耳宽为 0、字高非法、行宽为 0 三种落空态收口成文案键与建议快照；
 * 适用条件：纯 JVM 调度层，不持有画布与平台类型，本包与其他 host 子包互不 import）。
 *
 * 口径：三种空态按固定优先级命中——先查耳宽为 0，再查字高非法（≤0），最后查行宽为 0；
 * 文案键稳定供壳层接线取词，建议为整数规格无法自愈时的人工指引。
 */

/** 空态种类：就绪 / 耳宽为 0 / 字高非法 / 行宽为 0 / 未携入。 */
enum class EarblankKind {
    Ready,
    ZeroWidth,
    BadHeight,
    ZeroLine,
    None,
}

/**
 * 空态结果快照（不可变，外部只读）。
 *
 * @property earW 书耳宽 px；@property charH 字高 px；@property lineW 行宽 px。
 * @property copyKey 文案键；@property advice 落空态建议文案；@property kind 命中的空态种类。
 */
data class EarblankResult(
    val earW: Int,
    val charH: Int,
    val lineW: Int,
    val copyKey: String,
    val advice: String,
    val kind: EarblankKind,
)

/** 事件封闭集合：携入三项规格 / 复位；nowMs 由接线侧入参，Host 不取系统钟。 */
sealed interface EarblankEvent {

    /** 携入耳宽 earW、字高 charH、行宽 lineW；nowMs 仅打点不参与空态判定。 */
    data class CheckBlank(val earW: Int, val charH: Int, val lineW: Int, val nowMs: Long) : EarblankEvent

    /** 复位到未携入态；累计统计不清零。 */
    data object Reset : EarblankEvent
}

/** 本包内收口标记：常规 / 耳宽空态 / 字高空态 / 行宽空态 / 拒入 / 非法输入 / 幂等 / 复位。 */
enum class EarblankMark {

    /** 三项规格均有效，就绪。 */
    PLAIN,

    /** 耳宽为 0 空态。 */
    BLANK_WIDTH,

    /** 字高非法空态。 */
    BLANK_HEIGHT,

    /** 行宽为 0 空态。 */
    BLANK_LINE,

    /** Failed 或空态下被挡回的动作。 */
    REJECTED,

    /** 连续相同规格，状态未改。 */
    IDEMPOTENT,

    /** 非法整数输入进 Failed。 */
    INVALID,

    /** 复位事件。 */
    RESET,
}

/** 宿主四态：Ready / Degraded（空态提示挂起）/ Empty（未携入）/ Failed（非法输入）。 */
enum class EarblankStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
