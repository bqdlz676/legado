package io.legado.app.core.host.relicmerge

/**
 * 同名器物归并模型（纯 JVM 纯数据，不持有 UI / 平台类型；本包独立声明，不引用其他 host 包）。
 *
 * 口径：名称先做异体字归一，再剥离前后修饰语；归一后同名条目并为一组，
 * 出处数逐组累加，原始称谓按出现顺序保留为成员表。
 */

/**
 * 一条待归并记录。
 *
 * @property id 记录稳定编号，空串视为非法入参。
 * @property rawName 器物原始称谓，用于回执展示与成员表留存。
 * @property sourceCount 该记录已有的出处条数。
 */
data class MergeRecord(
    val id: String,
    val rawName: String,
    val sourceCount: Int,
)

/**
 * 一个归并后的器物组。
 *
 * @property key 归一化键，组内相同；不直接对外展示。
 * @property canonicalName 组内首条原始称谓，作为归并后称谓。
 * @property members 组内出现过的不同原始称谓，按首次出现顺序排列。
 * @property sourceCount 组内出处数累加值。
 */
data class MergedEntry(
    val key: String,
    val canonicalName: String,
    val members: List<String>,
    val sourceCount: Int,
)

/**
 * 归并事件回执集合。
 */
sealed interface MergeEvent {

    /** 输入一次归并：待归并记录 [records]。 */
    data class Probe(
        val records: List<MergeRecord>,
    ) : MergeEvent

    /** 归并结果回执：器物组只读表。 */
    data class Result(
        val groups: List<MergedEntry>,
    ) : MergeEvent
}
