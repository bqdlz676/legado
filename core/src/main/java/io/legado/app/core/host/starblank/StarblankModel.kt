package io.legado.app.core.host.starblank

/**
 * 星纹压印·空态收口纯 JVM 整数模型（为什么这样做：只收口角数为 0 / 半径非法 /
 * 笔宽为 0 三种空态到文案键与建议，不渲染、不取随机、不碰平台类型；适用条件：
 * 纯调度层，本包与其他 host 子包互不 import）。
 */

/** 空态类别：未判定 / 角数为 0 / 半径非法 / 笔宽为 0。 */
enum class BlankKind {
    /** 输入齐备，未落入空态。 */
    NONE,

    /** 角数为 0。 */
    ZERO_SPIKES,

    /** 半径非法（0 或负）。 */
    ILLEGAL_RADIUS,

    /** 笔宽为 0。 */
    ZERO_PEN,
}

/**
 * 空态记录（不可变，外部只读）。
 *
 * @property kind 空态类别。
 * @property messageKey 文案键（i18n 查表键，空态专用；NONE 时为空串）。
 * @property suggestion 处置建议（人话一句，空态专用；NONE 时为空串）。
 * @property spikes 原始角数。
 * @property radius 原始半径。
 * @property penWidth 原始笔宽。
 */
data class BlankRecord(
    val kind: BlankKind,
    val messageKey: String,
    val suggestion: String,
    val spikes: Int,
    val radius: Int,
    val penWidth: Int,
)

/**
 * 空态快照（不可变，外部只读）。
 *
 * @property record 本次判定的空态记录。
 * @property clamped 本次是否发生过软区间钳位。
 * @property idempotent 本次是否与上一条原始输入完全相同。
 * @property lastMs 最近一次被接受事件的时间戳（调用方入参，不取系统时钟）。
 */
data class BlankState(
    val record: BlankRecord,
    val clamped: Boolean,
    val idempotent: Boolean,
    val lastMs: Long,
)

/** 事件封闭集合：接线侧发动作，空态分类与文案键收口在 [StarblankHost]。 */
sealed interface StarblankEvent {

    /** 检视一组输入：角数 spikes、半径 radius、笔宽 penWidth、时间戳 nowMs。 */
    data class Inspect(val spikes: Int, val radius: Int, val penWidth: Int, val nowMs: Long) :
        StarblankEvent

    /** 复位到未检视态；累计统计不清零。 */
    data object Reset : StarblankEvent
}

/** 本包内收口标记：常规接受 / 区间钳位 / 空态或 Failed 拒入 / 重复幂等。 */
enum class StarblankMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 角数 / 半径 / 笔宽越软区间被钳回。 */
    CLAMPED,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 连续相同原始输入，重复事件幂等不改状态。 */
    IDEMPOTENT,
}

/** 宿主四态：Ready / Degraded（发生过钳位）/ Empty（落入空态）/ Failed（硬边界非法）。 */
enum class StarblankStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
