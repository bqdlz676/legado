package io.legado.app.core.host.exportmark

/**
 * 批注划线导出 · 条目装配模型（正文 · 划线分组与定位串）。
 * 纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明条目、分组与动作集合，
 * 不引用其他 host 包。
 */

/**
 * 单条划线条目。
 *
 * @property bookId 所属书籍唯一标识。
 * @property chapterIndex 所在章节全量下标（从 0 起）。
 * @property start 章内起始偏移（含），非负整数。
 * @property end 章内结束偏移（含），非负整数，不小于 start。
 * @property text 划线原文摘录。
 * @property note 批注；空串表示无批注。
 */
data class MarkEntry(
    val bookId: String,
    val chapterIndex: Int,
    val start: Int,
    val end: Int,
    val text: String,
    val note: String,
)

/**
 * 按章节聚合后的一组划线；组内已按位置升序。
 *
 * @property chapterIndex 章节全量下标。
 * @property entries 组内条目副本，start 升序、start 相同按 end 升序。
 */
data class MarkGroup(
    val chapterIndex: Int,
    val entries: List<MarkEntry>,
)

/**
 * 装配结果快照（不可变，外部只读）。
 *
 * @property groups 章节分组副本，章节下标升序。
 * @property total 装配后保留的条目总数。
 */
data class MarkAssembled(
    val groups: List<MarkGroup>,
    val total: Int,
)

/** 事件封闭集合：视觉侧发动作，装配规则收口在 [ExportmarkHost]。 */
sealed interface MarkEvent {

    /** 装载一批待装配条目。 */
    data class Load(val entries: List<MarkEntry>) : MarkEvent

    /** 数据源缺失 / 无法装载，落 Failed。 */
    data class DataMissing(val reason: String) : MarkEvent

    /** 复位：清空装配结果。 */
    data object Reset : MarkEvent
}

/** 处置标记：PLAIN 规整命中；DEDUPED 存在同键重复；REPAIRED 越界区间已钳制；INVALID 无有效条目。 */
enum class MarkVerdict { PLAIN, DEDUPED, REPAIRED, INVALID }

/** 宿主四态：Ready 有条目可装配；Degraded 条目经去重或钳制；Empty 无条目；Failed 数据源缺失。 */
enum class MarkStage { Ready, Degraded, Empty, Failed }

/**
 * 条目去重键：`bookId#chapterIndex#start#end`。
 * 为什么：同一书内同章同区间即同一条划线，批注与摘录差异不参与键，重复装载只保留先到者。
 */
fun markKey(entry: MarkEntry): String =
    entry.bookId + "#" + entry.chapterIndex + "#" + entry.start + "#" + entry.end

/** 引用定位串：`章@start-end`，供导出行回指原文位置。 */
fun locatorOf(entry: MarkEntry): String =
    entry.chapterIndex.toString() + "@" + entry.start + "-" + entry.end
