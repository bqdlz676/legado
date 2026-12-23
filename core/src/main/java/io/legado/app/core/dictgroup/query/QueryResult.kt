package io.legado.app.core.dictgroup.query

/**
 * 合并后的一条跨组命中：同词面跨组 / 跨来源归并为一条。
 *
 * @param word 折叠归一后词面
 * @param sources 命中该词面的来源标识序列，首见顺序去重
 * @param groupKeys 命中该词面的分组键序列，首见顺序去重（命中组标记）
 * @param exact `true` 为精确命中；`false` 为前缀命中
 * @param texts 各来源释义快照，次序与 [sources] 对齐
 */
data class HitMatch(
    val word: String,
    val sources: List<String>,
    val groupKeys: List<String>,
    val exact: Boolean,
    val texts: List<String>,
)

/**
 * 命中组标记：某分组键下命中的合并后条目数；供上层分组角标 / 高亮。
 *
 * @param groupKey 分组键
 * @param hitCount 该组命中的合并条目数（不计来源条数）
 */
data class GroupMark(
    val groupKey: String,
    val hitCount: Int,
)

/** 空白剔除留痕：原始下标 + 原文，供上游核对脏数据。 */
data class BlankDropped(
    val originalIndex: Int,
    val rawWord: String?,
)

/**
 * 检索留痕汇总：空白剔除、精确 / 前缀计数、命中组标记逐条可回源。
 *
 * 〔DUP 说明〕简单名 `Trace` 在 dictgroup 三包及既有 `dict.entry.*` / `dict.historyglue.*`
 * 各自声明，FQN 隔离，包间互不 import；详见批单 §DUP。
 */
data class Trace(
    val droppedBlanks: List<BlankDropped>,
    val exactCount: Int,
    val prefixCount: Int,
    val markedGroups: List<GroupMark>,
)

/**
 * 检索结论 sealed 两态；调用方按态分支，不允许把任一态读成 null 或空列表兜底。
 */
sealed interface QueryOutcome {

    /** 命中态：存在精确或前缀命中。条目次序为精确组在前、前缀组在后；组内按来源优先级 → 词面字典序。 */
    data class Matched(
        val matches: List<HitMatch>,
        val trace: Trace,
    ) : QueryOutcome

    /** 空态：查询词面为空白，或候选剔除空白后无任何命中。带原因与空白留痕交上层提示。 */
    data class Empty(
        val reason: String,
        val droppedBlanks: List<BlankDropped>,
    ) : QueryOutcome
}
