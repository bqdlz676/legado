package io.legado.app.core.dictgroup.order

/** 排序后的一条目：词面折叠归一，原始下标随条目回传，便于回源核对。 */
data class OrderedEntry(
    val originalIndex: Int,
    val word: String,
    val sourceId: String,
    val sourceRank: Int,
)

/** 排序后的桶：组键原样带回，条目按确定性次序排列。 */
data class OrderedBucket(
    val groupKey: String,
    val entries: List<OrderedEntry>,
)

/** 空白剔除留痕：原始下标 + 原文，供上游核对脏数据。 */
data class BlankDropped(
    val originalIndex: Int,
    val rawWord: String?,
)

/**
 * 重复项留痕：同词面 + 同来源视为重复；首现保留，后到条目记本痕并剔除。
 *
 * @param duplicateIndex 被剔除重复条目的原始下标
 * @param keptIndex 保留首现条目的原始下标
 * @param word 折叠后词面
 * @param sourceId 来源标识
 */
data class DuplicateDropped(
    val duplicateIndex: Int,
    val keptIndex: Int,
    val word: String,
    val sourceId: String,
)

/**
 * 排序留痕汇总：空白剔除、重复剔除、存活条目数、被剔空桶数逐条可回源。
 *
 * 〔DUP 说明〕简单名 `Trace` 在 dictgroup 三包及既有 `dict.entry.*` / `dict.historyglue.*`
 * 各自声明，FQN 隔离，包间互不 import；详见批单 §DUP。
 */
data class Trace(
    val droppedBlanks: List<BlankDropped>,
    val duplicates: List<DuplicateDropped>,
    val entryCount: Int,
    val droppedEmptyBuckets: Int,
)

/**
 * 排序结论 sealed 两态；调用方按态分支，不允许把任一态读成 null 或空列表兜底。
 */
sealed interface OrderOutcome {

    /** 排序态：至少一个桶有存活条目。桶按组键字典序升序，桶内条目按确定性次序排列。 */
    data class Ordered(
        val buckets: List<OrderedBucket>,
        val trace: Trace,
    ) : OrderOutcome

    /** 空态：输入桶序列为空，或全部桶剔除空白 / 重复后无存活条目。带原因与空白留痕。 */
    data class Empty(
        val reason: String,
        val droppedBlanks: List<BlankDropped>,
    ) : OrderOutcome
}
