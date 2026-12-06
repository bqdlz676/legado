package io.legado.app.core.dict.historyglue.merge

/**
 * 归并后的一条查词历史结论（同词面多次查询合并后的存活条目）。
 *
 * 〔字段口径〕
 * - [word]：折叠归一后的词面，归并与展示都认它；
 * - [count]：该词面被查询的总次数，同一词面每命中一次累加 1；
 * - [firstSeenAt]：首见时刻（同词面各次查询时刻取最早）；
 * - [lastSeenAt]：最近时刻（同词面各次查询时刻取最晚）；
 * - [firstSeenWord]：首见那次折叠后的词面；归并时词面保首见，后续变体不改写它。
 */
data class MergedEntry(
    val word: String,
    val count: Int,
    val firstSeenAt: Long,
    val lastSeenAt: Long,
    val firstSeenWord: String,
)

/**
 * 归并留痕汇总：空白剔除与重复合并逐条可回源；成功态必带本对象，字段为空列表表示该类未发生。
 *
 * 〔DUP 说明〕简单名 `Trace` 在三包内各自声明（merge / fuzzy / evict），靠 FQN 隔离，
 * 包间互不 import；详见批单 DUP 节。
 */
data class Trace(
    /** 折叠后为空白、未占位的原始查询清单（含 `null` 与全角空白）。 */
    val droppedBlanks: List<BlankQuery>,

    /** 归一后同词面、被合并掉的重复查询清单（保留条目另记 keptIndex）。 */
    val duplicates: List<MergedDuplicate>,
)

/** 空白剔除留痕：原始下标 + 原文（可能为 `null`），供上游核对是否脏数据。 */
data class BlankQuery(
    val originalIndex: Int,
    val rawWord: String?,
)

/** 重复合并留痕：被并掉的查询下标 + 保留条目下标 + 归一词面，可回源比对。 */
data class MergedDuplicate(
    val duplicateIndex: Int,
    val keptIndex: Int,
    val mergedWord: String,
)

/**
 * 归并结论（sealed 两态；调用方按态分支，不允许把任一态读成 `null` 或空列表兜底）。
 */
sealed interface MergeOutcome {

    /**
     * 归并成功态：存活条目序列 + 两类留痕。条目次序由 [HistoryMerger] 按首见时刻 / 首见下标
     * 确定性排定，不依赖哈希序与调用次序之外的任何随机因素。
     */
    data class Merged(
        val entries: List<MergedEntry>,
        val trace: Trace,
    ) : MergeOutcome

    /**
     * 空历史态：输入列表为空，或折叠后全部查询为空白。带原因与空白留痕交上层提示，
     * 不返回空 list 让展示层自行猜。
     */
    data class Empty(
        val reason: String,
        val droppedBlanks: List<BlankQuery>,
    ) : MergeOutcome
}
