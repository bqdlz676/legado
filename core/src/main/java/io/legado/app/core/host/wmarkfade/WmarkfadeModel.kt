package io.legado.app.core.host.wmarkfade

/**
 * 水印透明度衰减纯数据模型（纯 JVM 整数运算，不渲染、不碰平台类型；本包与其他 host 子包互不 import）。
 *
 * 收口口径：透明度 0–1000 + 距中心比 0–1000 → 实际不透明度、是否低于可读下限 120。
 * 全部运算只用整数；分母 1000 为常量非零，无需额外判零。
 */

/**
 * 衰减规格（不可变，外部只读；alpha 与 ratio 均为千分比整数）。
 *
 * @property alpha 原始透明度，合法域 [0, 1000]。
 * @property ratio 距中心比，0 居中心、1000 贴边缘，合法域 [0, 1000]。
 */
data class FadeSpec(
    val alpha: Int,
    val ratio: Int,
)

/**
 * 衰减快照（不可变，外部只读）。
 *
 * @property spec 当前规格回读。
 * @property opacity 折算后实际不透明度，整数千分比 [0, 1000]。
 * @property belowFloor 是否低于可读下限 120。
 * @property lastEventMs 最近一次事件的时间戳，由壳层下发，Host 不取系统时钟。
 */
data class FadeState(
    val spec: FadeSpec,
    val opacity: Int,
    val belowFloor: Boolean,
    val lastEventMs: Long,
)

/** 事件封闭集合：壳层发动作，衰减规则收口在 [WmarkfadeHost]。 */
sealed interface WmarkfadeEvent {

    /** 设原始透明度；nowMs 由壳层传入。 */
    data class SetAlpha(val alpha: Int, val nowMs: Long) : WmarkfadeEvent

    /** 设距中心比。 */
    data class SetRatio(val ratio: Int, val nowMs: Long) : WmarkfadeEvent

    /** 复位到未设透明度 / 距离比的空态；累计统计不清零。 */
    data object Reset : WmarkfadeEvent
}

/** 本包内收口标记：常规 / 越界钳制 / 拒入 / 非法 / 同参幂等 / 低于可读下限。 */
enum class WmarkfadeMark {

    /** 常规接受。 */
    PLAIN,

    /** 透明度或距离比越界被钳回区间。 */
    CLAMPED,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 入参不可解释，进 Failed。 */
    INVALID,

    /** 连续同参未改状态。 */
    IDEMPOTENT,

    /** 实际不透明度低于可读下限。 */
    LOW_READ,
}

/** 宿主四态：Ready / Degraded（钳制或低可读性）/ Empty（未设全）/ Failed（reason 空串表正常）。 */
sealed interface WmarkfadeStage {

    data object Ready : WmarkfadeStage

    data object Degraded : WmarkfadeStage

    data object Empty : WmarkfadeStage

    data object Failed : WmarkfadeStage
}
