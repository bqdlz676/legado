package io.legado.app.core.host.searchrecall

/** 多源召回模型：纯 JVM 纯数据，不持时钟、不触数据库与网络。 */

/** 命中位置档位：标题权重最高，作者次之，正文最低。 */
enum class RecallField(val weight: Int) {
    Title(3),
    Author(2),
    Body(1),
}

/** 单条召回命中；bookId 与 source 非空白才视为有效。 */
data class RecallHit(
    val bookId: String,
    val field: RecallField,
    val source: String,
)

/** 排序结果：id 按得分降序；附每条加权得分与去重来源条数。 */
data class RecallRanking(
    val ids: List<String>,
    val scores: Map<String, Int>,
    val sources: Map<String, Int>,
)

/** 宿主四态：Ready 全合法；Degraded 含被剔除非法命中；Empty 无源；Failed 全非法。 */
sealed interface RecallStage {

    data object Ready : RecallStage

    data object Degraded : RecallStage

    data object Empty : RecallStage

    data object Failed : RecallStage
}

/** 判定标记：Ok 全合法；Degraded 有命中被剔除；Invalid 全非法；EmptySource 无源。 */
enum class RecallMark {

    Ok,
    Degraded,
    Invalid,
    EmptySource,
}

/** 状态机输入事件封闭集合。 */
sealed interface RecallEvent {

    /** 源召回命中就绪，替换内部全量。 */
    data class DataReady(
        val hits: List<RecallHit>,
    ) : RecallEvent

    /** 按位置加权排序，生成当前榜单快照。 */
    data object Compile : RecallEvent

    /** 复位：清空命中与榜单；累计统计不清零。 */
    data object Reset : RecallEvent
}
