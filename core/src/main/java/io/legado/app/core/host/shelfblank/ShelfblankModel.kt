package io.legado.app.core.host.shelfblank

/**
 * 书架空态装配模型：无书 / 无分组 / 搜索无结果三种场景给出文案键与建议动作。
 * 纯 JVM 纯数据，不接 Compose / 平台类型，不读系统时钟。
 */

/**
 * 空态场景：[NO_BOOK] 书架无书；[NO_GROUP] 有书但无分组；
 * [SEARCH_NO_RESULT] 搜索过滤后无结果；[NONE] 无需展示空态。
 */
enum class BlankScene {
    NO_BOOK,
    NO_GROUP,
    SEARCH_NO_RESULT,
    NONE,
}

/**
 * 空态装配结果：scene 为场景，titleKey / subtitleKey 为文案键，
 * illustrationKey 为占位图键，actionKeys 为建议动作键列表（有序）。
 */
data class BlankSheet(
    val scene: BlankScene,
    val titleKey: String,
    val subtitleKey: String,
    val illustrationKey: String,
    val actionKeys: List<String>,
)

/**
 * 空态快照：sheet 为装配结果，bookCount / groupCount / resultCount 为入参计数。
 */
data class ShelfblankState(
    val sheet: BlankSheet,
    val bookCount: Int,
    val groupCount: Int,
    val resultCount: Int,
)

/**
 * 事件封闭集合：Host 只认这一集合，外部不得就地改状态。
 */
sealed interface ShelfblankEvent {
    /** 装配：传入书数、分组数、搜索结果数与当前查询长度。 */
    data class Assemble(
        val bookCount: Int,
        val groupCount: Int,
        val resultCount: Int,
        val queryLength: Int,
    ) : ShelfblankEvent

    /** 复位：回到无需空态快照；累计统计不清零。 */
    data object Reset : ShelfblankEvent
}

/**
 * 最近一次事件被 Host 如何处置。
 * [PLAIN] 常规；[ASSEMBLED] 装配出空态；[NONE] 无需空态；[INVALID] 计数非法。
 */
enum class BlankMark {
    PLAIN,
    ASSEMBLED,
    NONE,
    INVALID,
}

/**
 * 宿主四态：[Ready] 已装配空态；[Degraded] 兜底分支；[Empty] 无需空态；
 * [Failed] 入参计数非法。
 */
enum class BlankStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
