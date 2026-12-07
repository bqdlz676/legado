package io.legado.app.core.host.foliobind

/**
 * 对开折页 · 装订规格模型（纯 JVM 整数；为什么这样做：把折数、帖数与装订方式收口成
 * 不可变整数快照，是否需锁线、帖厚与总页数同包内推导；适用条件：不持画布、不取系统钟、
 * 本包与其他 host 子包互不 import，nowMs 一律由接线侧入参）。
 */

/** 装订方式：胶装。 */
const val METHOD_GLUE = 0

/** 装订方式：锁线。 */
const val METHOD_SEW = 1

/** 装订方式：钉装。 */
const val METHOD_STAPLE = 2

/**
 * 装订结果快照（不可变，外部只读）。
 *
 * @property folds 生效折数（夹紧后）；@property quires 帖数；@property method 装订方式编码。
 * @property needsSewing 是否需锁线：折数 > 2 或方式为锁线。
 * @property quireSheets 帖厚（折数 × 帖数，层口径）；@property totalPages 总页数（帖数 × 折数 × 2）。
 * @property methodLabel 装订方式中文标签，供壳层直接展示。
 */
data class BindResult(
    val folds: Int,
    val quires: Int,
    val method: Int,
    val needsSewing: Boolean,
    val quireSheets: Int,
    val totalPages: Int,
    val methodLabel: String,
)

/** 事件封闭集合：携入装订规格 / 复位；nowMs 为接线侧时间戳，仅打点不参与判定。 */
sealed interface BindEvent {

    /** 携入折数 folds、帖数 quires、装订方式 method；nowMs 仅作观测打点。 */
    data class SetSpec(val folds: Int, val quires: Int, val method: Int, val nowMs: Long) : BindEvent

    /** 复位到无规格态；累计统计不清零。 */
    data object Reset : BindEvent
}

/** 本包内收口标记：常规 / 折数超限夹紧 / 空态拒入 / 非法输入 / 幂等 / 复位。 */
enum class BindMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 折数超出上限被夹紧到 MAX_FOLDS。 */
    CLAMPED,

    /** 折数或帖数为 0，落空态。 */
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
enum class BindStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
