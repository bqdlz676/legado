package io.legado.app.core.host.errorblanky

/** 兜底情形封闭集合；PASS 表示常规透传，不触发兜底文案。 */
enum class BlankCase {
    /** 类别未命中，全类未识别。 */
    UNCLASSIFIED,

    /** 错误码缺失。 */
    MISSING_CODE,

    /** 错误消息为空。 */
    EMPTY_MESSAGE,

    /** 信息齐全，常规透传。 */
    PASS,
}

/** 一条兜底装配记录（只读，供历史观测与对账）。 */
data class BlankRecord(
    val case: BlankCase,
    val titleKey: String,
    val bodyKey: String,
    val reportSuggestion: String,
    val atMs: Long,
)

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class ErrorblankyHostState {
    /** 最近兜底已被人工忽略（Dismiss），历史保留。 */
    Ready,

    /** 最近一条为可继续观察的轻量兜底（消息为空或常规透传）。 */
    Degraded,

    /** 尚未装配任何兜底。 */
    Empty,

    /** 最近一条为类别未命中或缺码的重度兜底。 */
    Failed,
}

/** 事件封闭集合：调度侧只翻译事件，兜底规则收口在 Host。 */
sealed interface ErrorblankyEvent {

    /** 装配一条兜底；kindKnown 为分类是否命中，时间由 nowMs 携带。 */
    data class Assemble(
        val kindKnown: Boolean,
        val code: String,
        val message: String,
        val nowMs: Long,
    ) : ErrorblankyEvent

    /** 人工忽略当前兜底；不抹除历史，宿主回到 Ready。 */
    data object Dismiss : ErrorblankyEvent

    /** 复位到初始快照；累计统计不清零。 */
    data object Reset : ErrorblankyEvent
}

/**
 * 不可变状态快照（外部只读）。
 *
 * 尚无装配记录时 latest 取一条空串占位记录，不做 null 兜底。
 */
data class ErrorblankyState(
    val latest: BlankRecord,
    val history: List<BlankRecord>,
)
