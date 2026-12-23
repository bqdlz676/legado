package io.legado.app.core.host.importmap

/** 单条采样判定：单调推进 / 命中钳位 / 回退 / 非法入参。 */
enum class ImportmapVerdict {
    /** 偏移不小于上一条，百分比正常换算。 */
    MONOTONIC,

    /** 偏移越界被钳到 0 或 100。 */
    CLAMPED,

    /** 偏移小于上一条，非单调，流水线落 Failed。 */
    REGRESS,

    /** 入参本身非法（负偏移、总量非正）。 */
    INVALID,
}

/** 一条进度采样记录（只读，供历史观测与对账）。 */
data class ImportmapSample(
    val offset: Long,
    val total: Long,
    val percent: Int,
    val atMs: Long,
)

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class ImportmapHostState {
    /** 采样单调推进，未命中钳位。 */
    Ready,

    /** 出现过钳位（边界越界被收回 0–100）。 */
    Degraded,

    /** 尚未采样。 */
    Empty,

    /** 出现非单调回退或非法总量，不变量收口。 */
    Failed,
}

/** 事件封闭集合：调度侧只翻译事件，映射规则收口在 Host。 */
sealed interface ImportmapEvent {

    /** 上报一次读取偏移；总量 total 用于百分比换算。时间由 nowMs 携带。 */
    data class Observe(
        val offset: Long,
        val total: Long,
        val nowMs: Long,
    ) : ImportmapEvent

    /** 复位到初始快照；累计统计不清零。 */
    data object Reset : ImportmapEvent
}

/**
 * 不可变状态快照（外部只读）。
 *
 * 尚无采样时偏移与百分比取 0，总量取 0L，不做 null 兜底。
 */
data class ImportmapState(
    val lastOffset: Long,
    val lastPercent: Int,
    val total: Long,
    val monotonic: Boolean,
    val samples: List<ImportmapSample>,
)
