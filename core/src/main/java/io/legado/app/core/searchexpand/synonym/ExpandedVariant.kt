package io.legado.app.core.searchexpand.synonym

/**
 * 一条扩展结论：折叠归一后的主词面 + 同义 / 异体别名清单；[aliases] 首见顺序去重，
 * 不依赖哈希遍历次序。
 *
 * @param normalized 折叠归一后的词面，归并与展示都认它
 * @param aliases 挂接的别名（同义词 / 折叠前异体等）；次序来自内置样本表插入顺序，确定性可复现
 * @param reasons 归一来源标记：`exact` 原样保留 / `folded` 繁简异体折叠 / `synonym` 挂同义词；
 * 可多标，按命中次序排列，供上游区分展示口径
 */
data class ExpandedVariant(
    val normalized: String,
    val aliases: List<String>,
    val reasons: List<String>,
)

/** 空白剔除留痕：原始下标 + 原文（可能为 `null`），供上游核对是否脏数据。 */
data class DroppedBlank(
    val originalIndex: Int,
    val rawSurface: String?,
)

/**
 * 扩展留痕汇总：空白剔除与三类计数逐条可回源；成功态必带本对象，字段为 0 或空列表表示该类未发生。
 *
 * 〔DUP 说明〕简单名 `Trace` 在 synonym / queryplan / ranker 三包内各自声明，靠 FQN 隔离，
 * 包间互不 import；与既有 `dict/historyglue`、`dict/entry` 各包 `Trace` 亦 FQN 隔离，详见批单 DUP 节。
 */
data class Trace(
    /** 折叠后为空白、未占位的词面清单（含 `null` 与全角空白）。 */
    val droppedBlanks: List<DroppedBlank>,

    /** 原样保留、未折叠也未挂同义词的词面数。 */
    val exactCount: Int,

    /** 经繁简 / 异体折叠后归一的词面数。 */
    val foldedCount: Int,

    /** 挂接到至少一个同义词别名的词面数。 */
    val synonymCount: Int,

    /** 因别名超上限被截断丢弃的别名条数。 */
    val truncatedCount: Int,
)

/**
 * 扩展结论（sealed 两态；调用方按态分支，不允许把任一态读成 `null` 或空列表兜底）。
 */
sealed interface SynonymOutcome {

    /**
     * 扩展态：至少一条存活词面。条目按原始下标升序，确定性排序，不引入随机 / 哈希次序。
     */
    data class Expanded(
        val variants: List<ExpandedVariant>,
        val trace: Trace,
    ) : SynonymOutcome

    /**
     * 空态：输入序列为空，或词面全为空白。带原因与空白留痕交上层提示，
     * 不返回空 list 让展示层自行猜。
     */
    data class Empty(
        val reason: String,
        val droppedBlanks: List<DroppedBlank>,
    ) : SynonymOutcome
}
