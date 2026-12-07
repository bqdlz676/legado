package io.legado.app.core.host.relicnote

/**
 * 考据条目模型（纯 JVM 纯数据，不持有 UI / 平台类型；本包独立声明，不引用其他 host 包）。
 *
 * 口径：器物与出处（书 / 章 / 偏移）组为一条考据；重复出处合并为一条，
 * 缺字段的出处计入缺失数，整条目标 Degraded。
 */

/**
 * 一条出处引用。
 *
 * @property book 书名；空白视为缺出处。
 * @property chapter 章名；空白视为缺出处。
 * @property offset 在章节内的偏移下标；负数视为缺出处。
 */
data class SourceRef(
    val book: String,
    val chapter: String,
    val offset: Int,
)

/**
 * 一条考据条目。
 *
 * @property relicId 器物编号。
 * @property relicName 器物称谓。
 * @property sources 去重后的有效出处只读表。
 * @property missingSources 缺字段被剔出有效表的出处条数。
 */
data class NoteEntry(
    val relicId: String,
    val relicName: String,
    val sources: List<SourceRef>,
    val missingSources: Int,
)

/**
 * 考据事件回执集合。
 */
sealed interface NoteEvent {

    /** 输入一次条目编制：器物 [relicId] / [relicName] 与出处表 [sources]。 */
    data class Probe(
        val relicId: String,
        val relicName: String,
        val sources: List<SourceRef>,
    ) : NoteEvent

    /** 条目回执：编制后的考据条目。 */
    data class Result(
        val entry: NoteEntry,
    ) : NoteEvent
}
