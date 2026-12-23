package io.legado.app.core.host.exportrange

/**
 * 批注划线导出 · 范围计算模型（章节区间 / 已选条目的实际条数与首尾定位）。
 * 纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明条目、锚点与动作集合，
 * 不引用其他 host 包。
 */

/**
 * 参与范围计算的划线条目。
 *
 * @property bookId 所属书籍唯一标识。
 * @property chapterIndex 所在章节全量下标（从 0 起）。
 * @property start 章内起始偏移（含）。
 * @property end 章内结束偏移（含）。
 * @property text 划线原文摘录。
 */
data class RangeEntry(
    val bookId: String,
    val chapterIndex: Int,
    val start: Int,
    val end: Int,
    val text: String,
)

/**
 * 命中条目定位锚点；空结果下使用全零哨兵，不做 null 兜底。
 *
 * @property chapterIndex 章节全量下标。
 * @property start 章内起始偏移。
 * @property end 章内结束偏移。
 * @property locator 回指定位串 `章@start-end`。
 */
data class RangeAnchor(
    val chapterIndex: Int,
    val start: Int,
    val end: Int,
    val locator: String,
)

/**
 * 范围计算结果快照（不可变，外部只读）。
 *
 * @property count 实际命中条数。
 * @property first 命中序列首条锚点；count 为 0 时为哨兵。
 * @property last 命中序列末条锚点；count 为 0 时为哨兵。
 * @property fromChapter 归一化后的区间起章。
 * @property toChapter 归一化后的区间止章。
 */
data class RangeResult(
    val count: Int,
    val first: RangeAnchor,
    val last: RangeAnchor,
    val fromChapter: Int,
    val toChapter: Int,
)

/** 事件封闭集合：视觉侧发动作，范围规则收口在 [ExportrangeHost]。 */
sealed interface RangeEvent {

    /** 在给定条目上按章节区间解析；selectedOnly 为真时只保留 selectedKeys 内条目。 */
    data class Resolve(
        val entries: List<RangeEntry>,
        val fromChapter: Int,
        val toChapter: Int,
        val selectedOnly: Boolean,
        val selectedKeys: Set<String>,
    ) : RangeEvent

    /** 数据源缺失 / 无法装载，落 Failed。 */
    data class DataMissing(val reason: String) : RangeEvent

    /** 复位：清空范围结果。 */
    data object Reset : RangeEvent
}

/** 处置标记：PLAIN 规整命中；SWAPPED 区间起止已交换；EMPTY_HIT 无命中；INVALID 请求非法。 */
enum class RangeVerdict { PLAIN, SWAPPED, EMPTY_HIT, INVALID }

/** 宿主四态：Ready 有命中；Degraded 区间经交换修正；Empty 无命中；Failed 数据源缺失。 */
enum class RangeStage { Ready, Degraded, Empty, Failed }

/** 条目去重 / 勾选键：`bookId#chapterIndex#start#end`。 */
fun rangeKey(entry: RangeEntry): String =
    entry.bookId + "#" + entry.chapterIndex + "#" + entry.start + "#" + entry.end

/** 锚点定位串：`章@start-end`。 */
fun anchorLocator(entry: RangeEntry): String =
    entry.chapterIndex.toString() + "@" + entry.start + "-" + entry.end
