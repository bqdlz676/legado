package io.legado.app.core.host.loremerge

/**
 * 交叉引用合并模型（纯 JVM 纯数据，不持有 UI / 平台类型；本包独立声明，不引用其他 host 包）。
 *
 * 口径：同一事件键的两条记载并入一组，两处出处都保留；
 * 组内标题不一致即记冲突，组标记为冲突字段；同标题重复记载不另计冲突。
 */

/**
 * 一条待合并记载。
 *
 * @property id 记载稳定编号，空串视为非法入参。
 * @property eventKey 事件归并键；同键视为同一事件。
 * @property title 事件标题 / 简述，用于冲突比对。
 * @property source 出处文献，合并后保留。
 */
data class MergeRecord(
    val id: String,
    val eventKey: String,
    val title: String,
    val source: String,
)

/**
 * 合并后的事件组。
 *
 * @property eventKey 事件归并键。
 * @property titles 组内出现过的不同标题，按首次出现顺序排列。
 * @property sources 组内出现过的不同出处，按首次出现顺序排列。
 * @property conflicting 组内标题是否存在分歧；为 true 表示该组字段冲突。
 */
data class MergedEvent(
    val eventKey: String,
    val titles: List<String>,
    val sources: List<String>,
    val conflicting: Boolean,
)

/**
 * 合并事件回执集合。
 */
sealed interface MergeEvent {

    /** 输入一次合并：待合并记载 [records] 与入参时刻 [nowMs]。 */
    data class Probe(
        val records: List<MergeRecord>,
        val nowMs: Long,
    ) : MergeEvent

    /** 合并结果回执：事件组只读表。 */
    data class Result(
        val groups: List<MergedEvent>,
    ) : MergeEvent
}
