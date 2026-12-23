package io.legado.app.core.host.loreindex

/**
 * 条目索引树模型（纯 JVM 纯数据，不持有 UI / 平台类型；本包独立声明，不引用其他 host 包）。
 *
 * 口径：条目按 卷 / 篇 / 条 三级挂树；每级节点带同级序号与同级总数；
 * 缺一级时在该级补一个空槽节点，序号照常占位，不丢条目。
 */

/**
 * 一条待挂树记录。
 *
 * @property id 记录稳定编号，空串视为非法入参。
 * @property volume 卷名；空白表示缺卷级，落到空槽根节点。
 * @property chapter 篇名；空白表示缺篇级，落到空槽篇节点。
 * @property clause 条名；空白表示缺条级，落到空槽条节点。
 */
data class IndexRecord(
    val id: String,
    val volume: String,
    val chapter: String,
    val clause: String,
)

/**
 * 树节点。
 *
 * @property label 本级名称；空槽节点为空串。
 * @property ordinal 在同级兄弟中的序号，从 1 起。
 * @property total 同级兄弟总数。
 * @property children 下一级子节点，按首次出现顺序排列。
 */
data class IndexNode(
    val label: String,
    val ordinal: Int,
    val total: Int,
    val children: List<IndexNode>,
)

/**
 * 索引树事件回执集合。
 */
sealed interface IndexEvent {

    /** 输入一次挂树：待挂记录 [records] 与入参时刻 [nowMs]。 */
    data class Probe(
        val records: List<IndexRecord>,
        val nowMs: Long,
    ) : IndexEvent

    /** 挂树结果回执：根节点只读表。 */
    data class Result(
        val roots: List<IndexNode>,
    ) : IndexEvent
}
