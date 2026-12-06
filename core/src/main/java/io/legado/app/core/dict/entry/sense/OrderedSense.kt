package io.legado.app.core.dict.entry.sense

/**
 * 排序后的单条义项；文本已归一，原始下标保留供回源。
 *
 * @param originalIndex 原始义项序列下标；被去重或被裁条目同样凭它回源原始数据
 * @param text 归一后的义项正文
 * @param pos 归并后的词性档位；排序展示与分组都认它
 * @param frequency 常用度（负值已钳 0）；同词性内大者排前
 * @param sourceRank 来源优先级（负值已钳 `Int.MAX_VALUE`）；同常用度时小者排前
 */
data class OrderedSense(
    val originalIndex: Int,
    val text: String,
    val pos: SensePos,
    val frequency: Int,
    val sourceRank: Int,
)

/**
 * 排序留痕汇总：空白剔除与重复去重逐条可回源；成功态必带本对象，
 * 字段为空列表表示该类未发生。
 *
 * 〔DUP 说明〕简单名 `Trace` 在 lookup / sense / trim 三包内各自声明，靠 FQN 隔离，
 * 包间互不 import；详见批单 DUP 节。
 */
data class Trace(
    /** 归一后全空白、未占位的义项清单。 */
    val droppedBlanks: List<BlankDropped>,

    /** 归一后重复、被去重掉的义项清单（保留条目另记 keptIndex）。 */
    val deduplicated: List<DedupDropped>,
)

/** 空白剔除留痕：原始下标 + 原文（可能为 `null`），供上游核对是否脏数据。 */
data class BlankDropped(
    val originalIndex: Int,
    val rawText: String?,
)

/** 重复去重留痕：被去掉的重复条目下标 + 保留条目下标 + 归一文本，可回源比对。 */
data class DedupDropped(
    val duplicateIndex: Int,
    val keptIndex: Int,
    val normalizedText: String,
)

/**
 * 排序结论（sealed 两态；调用方按态分支，不允许把任一态读成 `null` 或空列表兜底）。
 */
sealed interface SenseOrderOutcome {

    /**
     * 排序成功态：有序义项序列 + 两类留痕。次序由 [SenseOrderer] 按
     * 词性 → 常用度 → 来源优先级 → 原始下标确定性排定，不依赖哈希序。
     */
    data class Ordered(
        val senses: List<OrderedSense>,
        val trace: Trace,
    ) : SenseOrderOutcome

    /**
     * 无义项态：输入为空，或归一后义项全被空白剔除。带原因与空白留痕交上层提示，
     * 不返回空 list 让展示层自行猜。
     */
    data class Empty(
        val reason: String,
        val droppedBlanks: List<BlankDropped>,
    ) : SenseOrderOutcome
}
