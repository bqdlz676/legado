package io.legado.app.core.dictgroup.grouping

/**
 * 分组结果桶：归类键、展示标签、命中策略与条目快照。
 * 条目保输入首见次序；桶内稳定排序属 order 包职责，本包不二次排序。
 *
 * @param key 归类键（确定性，供上层回查与合并）；兜底桶取 [DictGrouper.FALLBACK_KEY]
 * @param label 展示标签；单策略下与键一致，混合策略下为策略前缀后的原键，避免跨策略撞名
 * @param strategy 定桶策略；兜底桶为 null，便于上层区分「可归类 / 未归类」
 * @param entries 桶内条目快照，保输入首见次序，上层改不动原表
 */
data class GroupBucket(
    val key: String,
    val label: String,
    val strategy: GroupStrategy?,
    val entries: List<GroupRecord>,
)

/** 空白剔除留痕：原始下标 + 原文（可能为 null），供上游核对脏数据。 */
data class BlankDropped(
    val originalIndex: Int,
    val rawWord: String?,
)

/**
 * 分组留痕汇总：空白剔除、成桶数、被剔除空桶数、未归类条数逐条可回源。
 *
 * 〔DUP 说明〕简单名 `Trace` 在 dictgroup 三包及既有 `dict.entry.*`、`dict.historyglue.*`
 * 内各自声明，靠 FQN 隔离，包间互不 import；详见批单 §DUP。
 */
data class Trace(
    /** 折叠后为空白、未占位的语料条目清单（含 null 与全角空白）。 */
    val droppedBlanks: List<BlankDropped>,

    /** 输出中非空桶数。 */
    val groupCount: Int,

    /** 候选键中无成员、被剔除的空桶数；仅当调用方传入候选键清单时可能 >0。 */
    val droppedEmptyGroups: Int,

    /** 落入兜底桶的未归类条目数。 */
    val unclassifiedCount: Int,
)

/**
 * 分组结论 sealed 两态；调用方按态分支，不允许把任一态读成 null 或空列表兜底。
 */
sealed interface GroupOutcome {

    /** 分组态：至少存活一条条目。桶次序按键字典序升序，兜底桶恒在末位。 */
    data class Grouped(
        val buckets: List<GroupBucket>,
        val trace: Trace,
    ) : GroupOutcome

    /** 空态：输入为空，或语料剔除空白后无任何存活条目。带原因与空白留痕交上层提示。 */
    data class Empty(
        val reason: String,
        val droppedBlanks: List<BlankDropped>,
    ) : GroupOutcome
}
