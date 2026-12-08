package io.legado.app.core.host.shadowwipe

/**
 * 翻页扫影契约：按翻页进度与阴影带宽推算阴影位置、是否扫过中线与残余带宽度，
 * 纯 JVM 整数内核，不持有 UI / 平台类型；本包与其他 host 子目录互不 import。
 *
 * 口径：进度取千分比 0–1000；中线为 500；残余带宽 = 带宽 ×(1000−进度)/1000。
 */

/**
 * 单次扫影结果（不可变，外部只读）。
 *
 * @property progress 翻页进度 0–1000。
 * @property bandWidth 阴影带宽（整数像素口径）。
 * @property position 阴影当前位置，与进度同口径。
 * @property crossedMid 是否扫过中线（进度严格大于 500）。
 * @property residualWidth 残余带宽度。
 */
data class WipeBand(
    val progress: Int,
    val bandWidth: Int,
    val position: Int,
    val crossedMid: Boolean,
    val residualWidth: Int,
)

/**
 * 扫影快照（不可变，外部只读）。
 *
 * @property progress 最近一次进度。
 * @property bandWidth 最近一次带宽。
 * @property bands 最近若干次扫影记录，按时间升序。
 * @property crossedMid 最近一次是否扫过中线。
 * @property lastMs 最近一次事件的调用方时间戳。
 */
data class WipeState(
    val progress: Int,
    val bandWidth: Int,
    val bands: List<WipeBand>,
    val crossedMid: Boolean,
    val lastMs: Long,
)

/** 事件封闭集合：扫过一段、收窄残余带、复位；迁移规则收口在 [ShadowwipeHost]。 */
sealed interface WipeEvent {
    /** 记录一次翻页进度与阴影带宽。 */
    data class Sweep(val progress: Int, val bandWidth: Int, val nowMs: Long) : WipeEvent

    /** 残余带按增量收窄；delta ≤0 被拒。 */
    data class Residual(val delta: Int, val nowMs: Long) : WipeEvent

    /** 复位到无扫影空态。 */
    data class Reset(val nowMs: Long) : WipeEvent
}

/** 处置标记：常规 / 越界钳制 / 已过中线 / 拒入 / 非法输入。 */
enum class WipeMark {
    PLAIN,

    /** 进度或带宽越界被钳回。 */
    CLAMPED,

    /** 本次扫影已越过中线。 */
    CROSSED,

    /** 增量非正或 Failed 态下事件被挡回。 */
    REJECTED,

    /** 时间戳非法，状态机进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded / Empty / Failed，禁止 null 兜底。 */
enum class WipeStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
