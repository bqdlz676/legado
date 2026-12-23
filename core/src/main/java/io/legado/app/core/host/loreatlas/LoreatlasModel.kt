package io.legado.app.core.host.loreatlas

/**
 * 人物志索引模型（纯 JVM 纯数据，不持有 UI / 平台类型；本包独立声明，不引用其他 host 包）。
 *
 * 口径：每条人物记录按姓名与各字号分别挂索引；同名而朝代或出处不同者视为不同人，
 * 重名条目附消歧键；同朝代同出处的重复记录视为同人，不另计碰撞。
 */

/**
 * 一条待索引人物记录。
 *
 * @property id 人物稳定编号，空串视为非法入参。
 * @property name 姓名，用于主索引键，空串视为非法。
 * @property styleNames 字号 / 别名表，逐字挂索引；空白字号跳过不挂。
 * @property dynasty 朝代，消歧依据之一。
 * @property source 出处文献，消歧依据之一。
 */
data class AtlasPerson(
    val id: String,
    val name: String,
    val styleNames: List<String>,
    val dynasty: String,
    val source: String,
)

/**
 * 一条索引命中条目。
 *
 * @property lookupTerm 挂索引用的词（姓名或字号）。
 * @property personId 所属人物稳定编号。
 * @property name 人物姓名。
 * @property styleName 该条目对应的字号；按姓名挂索引时为空串。
 * @property dynasty 朝代。
 * @property source 出处文献。
 * @property disambiguation 消歧键；无重名碰撞时为空串，碰撞时为 `朝代@出处`。
 */
data class AtlasEntry(
    val lookupTerm: String,
    val personId: String,
    val name: String,
    val styleName: String,
    val dynasty: String,
    val source: String,
    val disambiguation: String,
)

/**
 * 索引事件回执集合。
 */
sealed interface AtlasEvent {

    /** 输入一次索引：待索引人物 [persons] 与入参时刻 [nowMs]。 */
    data class Probe(
        val persons: List<AtlasPerson>,
        val nowMs: Long,
    ) : AtlasEvent

    /** 索引结果回执：条目只读表。 */
    data class Result(
        val entries: List<AtlasEntry>,
    ) : AtlasEvent
}
