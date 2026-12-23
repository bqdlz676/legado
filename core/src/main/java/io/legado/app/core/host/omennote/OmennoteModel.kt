package io.legado.app.core.host.omennote

/**
 * 异象条目状态机模型。纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明自己的
 * 条目、合并键与状态枚举，不引用其他 host 包（siblingFree）。
 *
 * 口径：把异象、出处、年份、征应组成条目；同异象同出处同年份视为重复，合并并累加出现
 * 次数；年份缺省记 Degraded。时间一律 nowMs: Long 入参，年份用整数入参。
 */

/**
 * 待归档的一条异象记录。
 *
 * @property omen 异象名。
 * @property source 出处（篇章 / 卷次）。
 * @property year 纪年；缺省记 [YEAR_MISSING]。
 * @property response 对应征应叙述。
 */
data class NoteItem(
    val omen: String,
    val source: String,
    val year: Int,
    val response: String,
)

/**
 * 归档后的一条异象条目（不可变，外部只读）。
 *
 * @property omen 异象名。
 * @property source 出处。
 * @property year 纪年。
 * @property response 征应叙述。
 * @property occurrence 累计出现次数。
 */
data class NoteEntry(
    val omen: String,
    val source: String,
    val year: Int,
    val response: String,
    val occurrence: Int,
)

/**
 * 条目快照（不可变，外部只读）。
 *
 * @property entries 归档条目，保持首次出现顺序。
 * @property entryCount 条目总数。
 * @property mergedCount 被合并掉的重复记录数。
 * @property notedAt 本次归档时间戳（nowMs 入参原样留存）。
 */
data class NoteState(
    val entries: List<NoteEntry>,
    val entryCount: Int,
    val mergedCount: Int,
    val notedAt: Long,
)

/** 事件封闭集合：归档侧发动作，迁移规则收口在 [OmennoteHost]。 */
sealed interface OmennoteEvent {

    /** 记录序列就绪，携带本次归档时间戳。 */
    data class NoteReady(val items: List<NoteItem>, val nowMs: Long) : OmennoteEvent

    /** 记录源缺失 / 无法装载，落 Failed。 */
    data class NoteMissing(val reason: String) : OmennoteEvent

    /** 复位：清空条目与统计，回 Empty。 */
    data object Reset : OmennoteEvent
}

/** 本包内收口标记。[PLAIN] 常规；[INVALID] 源缺失；[DEGRADED] 有年份缺省条目。 */
enum class NoteMark {
    PLAIN,
    INVALID,
    DEGRADED,
}

/**
 * 宿主四态：[Ready] 常规；[Degraded] 有年份缺省条目；[Empty] 零有效记录；
 * [Failed] 源缺失，携带可读原因。
 */
enum class NoteStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
