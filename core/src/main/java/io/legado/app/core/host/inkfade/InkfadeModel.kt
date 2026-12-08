package io.legado.app.core.host.inkfade

/**
 * 墨晕衰减纯 JVM 整数模型（为什么这样做：只收口出生时刻与初始半径到当前半径 / 不透明度
 * 的整数折算，不渲染、不取系统钟、不碰平台类型；适用条件：纯调度层，本包与其他 host
 * 子包互不 import）。
 */

/**
 * 墨晕规格（不可变，外部只读）。
 *
 * @property initialRadius 初始半径（整数 px，钳到 [RADIUS_MIN, RADIUS_MAX]）。
 * @property bornAtMs 出生时刻（毫秒时间戳，由调用方入参，宿主不自行取钟）。
 */
data class FadeSpec(
    val initialRadius: Int,
    val bornAtMs: Long,
)

/**
 * 墨晕衰减状态快照（不可变，外部只读）。
 *
 * @property initialRadius 钳位后的初始半径。
 * @property bornAtMs 出生时刻。
 * @property elapsedMs 已流逝时长（毫秒，负数倒流钳到 0）。
 * @property radius 当前半径（整数 px，衰减末段为 0）。
 * @property opacity 当前不透明度（整数 0–1000）。
 * @property expired 是否已衰减完毕。
 */
data class FadeState(
    val initialRadius: Int,
    val bornAtMs: Long,
    val elapsedMs: Long,
    val radius: Int,
    val opacity: Int,
    val expired: Boolean,
)

/** 事件封闭集合：书案侧发动作，衰减折算与区间钳制规则收口在 [InkfadeHost]。 */
sealed interface InkfadeEvent {

    /** 开始一道墨晕：初始半径 initialRadius，出生时刻 bornAtMs。 */
    data class StartFade(val initialRadius: Int, val bornAtMs: Long) : InkfadeEvent

    /** 按调用方给出的当前时刻 nowMs 推进一步衰减。 */
    data class Tick(val nowMs: Long) : InkfadeEvent

    /** 复位到未开始态；累计统计不清零。 */
    data object Reset : InkfadeEvent
}

/** 本包内收口标记：常规接受 / 区间钳位或时间倒流 / 空态或 Failed 拒入 / 重复幂等。 */
enum class InkfadeMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 半径越软区间被钳回，或 nowMs 早于 bornAtMs 被钳回。 */
    CLAMPED,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 连续相同原始输入，重复事件幂等不改状态。 */
    IDEMPOTENT,
}

/** 宿主四态：Ready / Degraded（钳位或倒流）/ Empty（未开始墨晕）/ Failed（硬边界非法）。 */
enum class InkfadeStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
