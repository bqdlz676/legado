package io.legado.app.core.host.notefilter

/**
 * 批注筛选器组合模型（纯 JVM 纯数据，不持有 UI / 平台类型；本包独立声明事件与状态，
 * 不引用其他 host 包）。
 *
 * 主题：按类型（划线 / 想法 / 书签）与关键词做交集过滤，给出命中数与剩余条件数。
 */

/** 批注类型：划线、想法、书签三类。 */
enum class NoteFilterKind {
    UNDERLINE,
    THOUGHT,
    BOOKMARK,
}

/**
 * 一条待筛选批注。
 *
 * @property id 条目唯一标识；完全同 id 只保留首条。
 * @property kind 批注类型。
 * @property chapterIndex 章节序号（非负，非法值在 Host 侧拒收）。
 * @property offset 章内偏移（非负，非法值在 Host 侧拒收）。
 * @property text 批注正文，关键词匹配作用于此字段。
 */
data class FilterEntry(
    val id: String,
    val kind: NoteFilterKind,
    val chapterIndex: Int,
    val offset: Int,
    val text: String,
)

/** 宿主显式四态：Ready 常规；Degraded 有拒收或去重；Empty 零条目或零命中；Failed 装载失败。 */
enum class FilterStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/** 最近一次事件处置标记：PLAIN 通过；INVALID 非法支路；DEGRADED 有损耗收口。 */
enum class FilterMark {
    PLAIN,
    INVALID,
    DEGRADED,
}

/** 筛选快照封闭集合（不可变）。 */
sealed interface FilterState {

    /** 命中装配完成：hits 为交集结果，conditionCount 为当前生效条件数。 */
    data class Ready(
        val hits: List<FilterEntry>,
        val hitCount: Int,
        val activeKinds: Set<NoteFilterKind>,
        val keyword: String,
        val conditionCount: Int,
    ) : FilterState

    /** 有损耗收口：条目被拒收或同 id 去重，筛选口径与 [Ready] 一致。 */
    data class Degraded(
        val hits: List<FilterEntry>,
        val hitCount: Int,
        val activeKinds: Set<NoteFilterKind>,
        val keyword: String,
        val conditionCount: Int,
        val issue: String,
    ) : FilterState

    /** 零条目或零命中，携带原因码与当前筛选条件（供空态提示复用）。 */
    data class Empty(
        val reason: String,
        val activeKinds: Set<NoteFilterKind>,
        val keyword: String,
    ) : FilterState

    /** 装载失败，携带可读原因。 */
    data class Failed(
        val reason: String,
    ) : FilterState
}

/** 事件封闭集合：动作只经此进入 [NoteFilterHost]。 */
sealed interface FilterEvent {

    /** 批注全量就绪（全量替换，先去重、再拒收非法坐标）。 */
    data class DataReady(val list: List<FilterEntry>) : FilterEvent

    /** 批注源缺失 / 无法装载，落 Failed。 */
    data class DataMissing(val reason: String) : FilterEvent

    /** 按类型过滤；空集表示不限类型。 */
    data class ApplyKind(val set: Set<NoteFilterKind>) : FilterEvent

    /** 按关键词过滤；空串表示不限关键词。 */
    data class ApplyKeyword(val word: String) : FilterEvent

    /** 清空类型与关键词条件，恢复全量可见。 */
    data object ClearFilter : FilterEvent

    /** 复位：清空批注与条件，回 Empty。 */
    data object Reset : FilterEvent
}
