package io.legado.app.core.host.starcount

/**
 * 星纹压印·版心排布纯 JVM 整数模型（为什么这样做：只收口版心宽 / 星径 / 行数到每行
 * 容星数与总星数整数表，不渲染、不取随机、不碰平台类型；适用条件：纯调度层，
 * 本包与其他 host 子包互不 import）。
 */

/**
 * 排布规格（不可变，外部只读）。
 *
 * @property pageWidth 版心宽（整数，软区间 [PAGE_MIN, PAGE_MAX]，越界钳位）。
 * @property starDiameter 星径（整数，软区间 [DIAM_MIN, DIAM_MAX]，越界钳位）。
 * @property rows 行数（整数，软区间 [ROW_MIN, ROW_MAX]，越界钳位）。
 */
data class CountSpec(
    val pageWidth: Int,
    val starDiameter: Int,
    val rows: Int,
)

/**
 * 单行排布记录（不可变）。
 *
 * @property rowIndex 行序号（0 起）。
 * @property starsInRow 本行可容星数（整数，版心宽 / 星径，整除）。
 * @property halfOffset 本行是否相对上行错位半个星径。
 */
data class CountSlot(
    val rowIndex: Int,
    val starsInRow: Int,
    val halfOffset: Boolean,
)

/**
 * 排布状态快照（不可变，外部只读）。
 *
 * @property spec 钳位后的规格。
 * @property slots 逐行排布表；未提交时为空表。
 * @property perRow 每行可容星数（整数，版心宽 / 星径）。
 * @property totalStars 总星数（整数，每行容星数 × 行数）。
 * @property staggerNeeded 是否需要隔行错位（每行容星数不超过 3）。
 * @property clamped 本次是否发生过软区间钳位。
 * @property idempotent 本次是否与上一条原始输入完全相同。
 * @property lastMs 最近一次被接受事件的时间戳（调用方入参，不取系统时钟）。
 */
data class CountState(
    val spec: CountSpec,
    val slots: List<CountSlot>,
    val perRow: Int,
    val totalStars: Int,
    val staggerNeeded: Boolean,
    val clamped: Boolean,
    val idempotent: Boolean,
    val lastMs: Long,
)

/** 事件封闭集合：接线侧发动作，容星数 / 错位规则收口在 [StarcountHost]。 */
sealed interface StarcountEvent {

    /** 提交一次排布：版心宽 pageWidth、星径 starDiameter、行数 rows、时间戳 nowMs。 */
    data class SetCount(
        val pageWidth: Int,
        val starDiameter: Int,
        val rows: Int,
        val nowMs: Long,
    ) : StarcountEvent

    /** 复位到未提交态；累计统计不清零。 */
    data object Reset : StarcountEvent
}

/** 本包内收口标记：常规接受 / 区间钳位 / 空态或 Failed 拒入 / 重复幂等。 */
enum class StarcountMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 版心宽 / 星径 / 行数越软区间被钳回。 */
    CLAMPED,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 连续相同原始输入，重复事件幂等不改状态。 */
    IDEMPOTENT,
}

/** 宿主四态：Ready / Degraded（发生过钳位）/ Empty（未提交排布）/ Failed（硬边界非法）。 */
enum class StarcountStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
