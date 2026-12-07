package io.legado.app.core.searchexpand.queryplan

/**
 * 切分后的一个词元：保留 / 剔除都带原因留痕，供上游核对切分口径。
 *
 * @param originalIndex 所属原始请求下标；批量规划时凭它回源到 [PlanQuery]
 * @param text 词面原文；保留原形不做大小写归一，停用词比较在规划器内另做小写折叠
 * @param position 在切分序列中的下标；确定性排序键，重排后不许丢
 * @param kept `true` 为保留入检索词；`false` 为停用词剔除（回落全通过态下不再有 false）
 * @param reason 标记口径：`keep` 保留 / `stopword` 停用词 / `passAll` 回落全通过保留
 */
data class PlannedToken(
    val originalIndex: Int,
    val text: String,
    val position: Int,
    val kept: Boolean,
    val reason: String,
)

/** 空白 / 无片段剔除留痕：原始下标 + 原文（可能为 `null`），供上游核对脏数据。 */
data class DroppedSlot(
    val originalIndex: Int,
    val rawText: String?,
)

/**
 * 规划留痕汇总：停用词剔除与回落标记逐条可回源；成功 / 回落态必带本对象。
 *
 * 〔DUP 说明〕简单名 `Trace` 在 synonym / queryplan / ranker 三包内各自声明，靠 FQN 隔离，
 * 包间互不 import；与既有 `dict/historyglue`、`dict/entry` 各包 `Trace` 亦 FQN 隔离，详见批单 DUP 节。
 */
data class Trace(
    /** 折叠后为空白、未占位的请求清单（含 `null` 与全角空白）。 */
    val droppedBlanks: List<DroppedSlot>,

    /** 被判停用词剔除的词元数（回落全通过前的口径，回落态不重复扣减）。 */
    val stopwordCount: Int,

    /** 切分出的词元总数（含被剔除的停用词）。 */
    val tokenCount: Int,

    /** `true` 为停用词剔除后无存活词，已回落全通过；`false` 为正常规划。 */
    val fallbackPassAll: Boolean,
)

/**
 * 规划结论（sealed 三态；调用方按态分支，不允许把任一态读成 `null` 或空列表兜底）。
 */
sealed interface PlanOutcome {

    /**
     * 正常规划态：剔除停用词后仍有存活词元。词元按切分位置升序，确定性排序。
     */
    data class Planned(
        val tokens: List<PlannedToken>,
        val trace: Trace,
    ) : PlanOutcome

    /**
     * 回落全通过态：停用词剔除后存活词元为空，为避免把查询裁成空串，
     * 保留切分出的全部片段（停用词一并放行），带回落标记交上层，不编造检索词。
     */
    data class PassAll(
        val tokens: List<PlannedToken>,
        val trace: Trace,
    ) : PlanOutcome

    /**
     * 空态：查询原文为空白，或切分后无任何有效片段。带原因与留痕交上层提示，
     * 不返回空 list 让展示层自行猜。
     */
    data class Empty(
        val reason: String,
        val droppedBlanks: List<DroppedSlot>,
    ) : PlanOutcome
}
