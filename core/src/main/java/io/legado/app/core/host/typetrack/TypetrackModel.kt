package io.legado.app.core.host.typetrack

/** 字距模式封闭集合：紧排 / 正常 / 松排。 */
enum class TrackMode {
    /** 紧排：字间距为负，挤压相邻字。 */
    TIGHT,

    /** 正常：字间距为零，保持字面原宽。 */
    NORMAL,

    /** 松排：字间距为正，拉开字距。 */
    LOOSE,
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class TypetrackHostState {
    /** 字距模式与字数均有效，量宽结果可直接上屏。 */
    Ready,

    /** 字数为零，没有可量宽的实义字符。 */
    Degraded,

    /** 尚未发起过字距量宽。 */
    Empty,

    /** 字号非正或字数为负。 */
    Failed,
}

/** 一次字距量宽结论：模式、字数、字号、单字字距、整行宽增量与是否提前换行。 */
data class TypetrackResult(
    val mode: TrackMode,
    val glyphCount: Int,
    val fontPx: Int,
    val trackingPx: Int,
    val lineWidthDelta: Int,
    val earlyWrap: Boolean,
    val atMs: Long,
)

/** 事件封闭集合：调度侧只翻译事件，量宽判定收口在 Host。 */
sealed interface TypetrackEvent {

    /** 发起一次量宽：模式、字数、字号（px）；nowMs 由外部携带。 */
    data class Measure(
        val mode: TrackMode,
        val glyphCount: Int,
        val fontPx: Int,
        val nowMs: Long,
    ) : TypetrackEvent

    /** 复位到初始快照；累计统计不清零。 */
    data object Reset : TypetrackEvent
}

/**
 * 不可变状态快照（外部只读）。
 *
 * 尚未量宽时 latest 取一条全零占位结论，不做 null 兜底。
 */
data class TypetrackState(
    val latest: TypetrackResult,
    val history: List<TypetrackResult>,
)
