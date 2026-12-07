package io.legado.app.core.host.folioblank

/**
 * 对开折页 · 空态分流模型（纯 JVM 整数；为什么这样做：全张宽为 0、折数为 0、版心非法
 * 三种空态各自收口文案键与建议，壳层按键取展示文案；适用条件：不持画布、不取系统钟、
 * 本包与其他 host 子包互不 import，nowMs 一律由接线侧入参）。
 */

/** 空态类别：规格有效，非空态。 */
const val KIND_NONE = 0

/** 空态类别：全张宽为 0。 */
const val KIND_FULL_ZERO = 1

/** 空态类别：折数为 0。 */
const val KIND_FOLDS_ZERO = 2

/** 空态类别：版心非法（左界大于右界）。 */
const val KIND_BODY_ILLEGAL = 3

/**
 * 空态分流结果快照（不可变，外部只读）。
 *
 * @property kind 空态类别编码；@property messageKey 展示文案键；@property suggestion 兜底建议。
 * @property fullW 全张宽 px；@property folds 折数；@property bodyL 版心左界；@property bodyR 版心右界。
 */
data class BlankResult(
    val kind: Int,
    val messageKey: String,
    val suggestion: String,
    val fullW: Int,
    val folds: Int,
    val bodyL: Int,
    val bodyR: Int,
)

/** 事件封闭集合：探入规格分流空态 / 复位；nowMs 为接线侧时间戳，仅打点不参与判定。 */
sealed interface BlankEvent {

    /** 携入全张宽 fullW、折数 folds、版心左右界 bodyL/bodyR；nowMs 仅作观测打点。 */
    data class Probe(
        val fullW: Int,
        val folds: Int,
        val bodyL: Int,
        val bodyR: Int,
        val nowMs: Long,
    ) : BlankEvent

    /** 复位到无规格态；累计统计不清零。 */
    data object Reset : BlankEvent
}

/** 本包内收口标记：常规 / 空态分流 / 非法输入 / 幂等 / 复位。 */
enum class BlankMark {

    /** 规格有效，常规接受。 */
    PLAIN,

    /** 落入某一空态分支。 */
    EMPTY,

    /** Failed 下被挡回的动作。 */
    REJECTED,

    /** 非法整数输入进 Failed。 */
    INVALID,

    /** 连续相同探入，状态未改。 */
    IDEMPOTENT,

    /** 复位事件。 */
    RESET,
}

/** 宿主四态：Ready（规格有效）/ Empty（三种空态）/ Failed（非法输入）；本包无降级分支。 */
enum class BlankStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
