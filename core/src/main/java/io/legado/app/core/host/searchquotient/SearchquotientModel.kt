package io.legado.app.core.host.searchquotient

/** 搜索质量指标模型：纯 JVM 纯数据，不持时钟、不触数据库与网络。 */

/** 指标输入：命中数、总库数、首条命中位次（可空表示缺失）。 */
data class QuotientInput(
    val hits: Int,
    val total: Int,
    val rank: Int?,
)

/** 指标汇总：召回率、倒数排名、原始计数与位次。 */
data class QuotientSummary(
    val recall: Float,
    val reciprocalRank: Float,
    val hits: Int,
    val total: Int,
    val rank: Int?,
)

/** 宿主四态：Ready 全合法；Degraded 缺位次或计数越界；Empty 缺总库数；Failed 计数为负。 */
sealed interface QuotientStage {

    data object Ready : QuotientStage

    data object Degraded : QuotientStage

    data object Empty : QuotientStage

    data object Failed : QuotientStage
}

/** 判定标记：Ok 全合法；Degraded 缺位次或越界；Invalid 计数为负；EmptySource 缺总库数。 */
enum class QuotientMark {

    Ok,
    Degraded,
    Invalid,
    EmptySource,
}

/** 状态机输入事件封闭集合。 */
sealed interface QuotientEvent {

    /** 指标输入就绪，替换内部全量。 */
    data class DataReady(
        val input: QuotientInput,
    ) : QuotientEvent

    /** 计算召回率与倒数排名，生成当前汇总快照。 */
    data object Compile : QuotientEvent

    /** 复位：清空输入与汇总；累计统计不清零。 */
    data object Reset : QuotientEvent
}
