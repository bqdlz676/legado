package io.legado.app.core.dict.entry.trim

/**
 * 裁剪后的单条释义；原始下标保留供回源。
 *
 * @param originalIndex 原始义项序列下标；被截断条目同样凭它回源原始数据
 * @param text 裁剪后正文；被截断时末尾挂省略号 [SenseTrimmer.ELLIPSIS]
 * @param truncated `true` 表示正文超上限被句界 / 硬截断；`false` 为原文未截
 * @param cutAt 截断点字符下标（保留段长度，不含省略号）；未截为 0
 */
data class TrimmedSense(
    val originalIndex: Int,
    val text: String,
    val truncated: Boolean,
    val cutAt: Int,
)

/**
 * 裁剪留痕汇总：空白剔除与逐条截断标记可回源；成功态必带本对象，
 * 字段为空列表 / `false` 表示该类未发生。
 *
 * 〔DUP 说明〕简单名 `Trace` 在 lookup / sense / trim 三包内各自声明，靠 FQN 隔离，
 * 包间互不 import；详见批单 DUP 节。
 */
data class Trace(
    /** 归一后全空白、未占位的义项清单。 */
    val droppedBlanks: List<BlankDropped>,

    /** 被截断的义项标记清单；对应条目在 [TrimmedSense.truncated] 标「截断」。 */
    val truncated: List<TruncatedMark>,

    /** `true` 表示首条存活义项按口径完整保留、未做句界截断。 */
    val firstIntact: Boolean,
)

/** 空白剔除留痕：原始下标 + 原文（可能为 `null`），供上游核对是否脏数据。 */
data class BlankDropped(
    val originalIndex: Int,
    val rawText: String?,
)

/** 截断留痕：被截条目的原始下标、截断点与口径（句界 / 硬切），供上游按需展开查看。 */
data class TruncatedMark(
    val originalIndex: Int,
    val cutAt: Int,
    val reason: String,
)

/**
 * 裁剪结论（sealed 两态；调用方按态分支，不允许把任一态读成 `null` 或空列表兜底）。
 */
sealed interface TrimOutcome {

    /**
     * 裁剪成功态：有序义项序列 + 裁剪留痕。次序保持原始存活次序，不在本件内重排。
     */
    data class Trimmed(
        val senses: List<TrimmedSense>,
        val trace: Trace,
    ) : TrimOutcome

    /**
     * 无释义态：输入为空，或归一后义项全被空白剔除。带原因与空白留痕交上层提示，
     * 不返回空 list 让展示层自行猜。
     */
    data class Empty(
        val reason: String,
        val droppedBlanks: List<BlankDropped>,
    ) : TrimOutcome
}
